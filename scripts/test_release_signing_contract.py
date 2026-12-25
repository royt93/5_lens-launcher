#!/usr/bin/env python3
"""Contract tests for repository-safe Android release signing configuration."""

from pathlib import Path
import re
import subprocess
import unittest


ROOT = Path(__file__).resolve().parents[1]


class ReleaseSigningContractTest(unittest.TestCase):
    def test_no_keystore_is_tracked(self) -> None:
        tracked = subprocess.run(
            ["git", "ls-files"],
            cwd=ROOT,
            check=True,
            capture_output=True,
            text=True,
        ).stdout.splitlines()

        forbidden_suffixes = {".jks", ".keystore", ".p12", ".pfx"}
        offenders = [path for path in tracked if Path(path).suffix.lower() in forbidden_suffixes]
        self.assertEqual([], offenders, f"Tracked signing artifacts: {offenders}")

    def test_history_redaction_expressions_are_not_tracked(self) -> None:
        tracked = subprocess.run(
            ["git", "ls-files"], cwd=ROOT, check=True, capture_output=True, text=True
        ).stdout.splitlines()
        offenders = [path for path in tracked if "redact-expressions" in path]
        self.assertEqual([], offenders, "The expressions hold the real passwords; keep them outside the repo")

    def test_purge_script_reads_expressions_from_outside_the_repo_and_checks_the_result(self) -> None:
        script = (ROOT / "scripts" / "purge-keystore-history.sh").read_text(encoding="utf-8")
        self.assertNotIn("scripts/keystore-history-redact-expressions.txt", script)
        self.assertIn("PURGE_EXPRESSIONS", script)
        self.assertIn("REMOVED_MARKER", script, "a comment line in the expressions file corrupts every file")

    def test_tracked_gradle_properties_have_no_signing_secrets(self) -> None:
        content = (ROOT / "gradle.properties").read_text(encoding="utf-8")
        self.assertIsNone(
            re.search(r"(?m)^(KS_ALIAS|KS_PW|storePassword|keyPassword)\s*=", content),
            "Signing credential remains in gradle.properties",
        )

    def test_build_uses_external_signing_inputs(self) -> None:
        build_script = (ROOT / "app" / "build.gradle").read_text(encoding="utf-8")
        required_environment_names = {
            "ANDROID_RELEASE_STORE_FILE",
            "ANDROID_RELEASE_STORE_PASSWORD",
            "ANDROID_RELEASE_KEY_ALIAS",
            "ANDROID_RELEASE_KEY_PASSWORD",
        }
        for name in required_environment_names:
            self.assertIn(name, build_script)
        self.assertIn("LENSLAUNCHER_PRIVATE_CONFIG_DIR", build_script)
        self.assertIn("app.properties", build_script)
        self.assertNotIn("keystore.properties", build_script)
        self.assertIn("gradle.taskGraph.whenReady", build_script)
        self.assertIn("createsReleaseArtifact", build_script)
        self.assertNotIn('file("keystore.jks")', build_script)
        self.assertNotIn("KS_PW", build_script)
        self.assertNotIn("findProperty", build_script, "signing must not read tracked gradle properties")

    def test_private_config_dir_can_come_from_untracked_local_properties(self) -> None:
        build_script = (ROOT / "app" / "build.gradle").read_text()
        self.assertIn("lenslauncher.privateConfigDir", build_script)
        self.assertIn("local.properties", build_script)
        env_pos = build_script.index("LENSLAUNCHER_PRIVATE_CONFIG_DIR")
        local_pos = build_script.index("lenslauncher.privateConfigDir")
        fixed_pos = build_script.index("/Users/loitran/AndroidStudioProjects/@mckimquyen/myKeyStore")
        self.assertLess(env_pos, local_pos, "environment variable must win over local.properties")
        self.assertLess(local_pos, fixed_pos, "local.properties must win over the built-in paths")
        self.assertIn("has no app.properties", build_script)
        ignored = (ROOT / ".gitignore").read_text().splitlines()
        self.assertIn("local.properties", ignored, "local.properties must stay untracked")

    def test_signing_guard_still_matches_real_release_tasks_but_not_benchmark_ones(self) -> None:
        """PERF-004: the guard was narrowed to let the baseline-profile plugin's synthetic
        benchmarkRelease/nonMinifiedRelease build types run without a production keystore
        (they're on-device-only, unsigned-by-design artifacts). This proves the narrowing is
        exact — a real release task still trips the guard, only the two carve-outs don't."""
        build_script = (ROOT / "app" / "build.gradle").read_text(encoding="utf-8")

        guard_match = re.search(
            r"def createsReleaseArtifact = taskGraph\.allTasks\.any \{ task ->(.*?)\n {4}\}",
            build_script,
            re.DOTALL,
        )
        self.assertIsNotNone(guard_match, "createsReleaseArtifact predicate not found")
        guard_body = guard_match.group(1)
        self.assertIn("benchmark", guard_body)
        self.assertIn("nonminified", guard_body)

        task_name_pattern = re.search(
            r"task\.name\.toLowerCase\(Locale\.ROOT\)\.matches\((/.*?/)\)",
            guard_body,
        )
        self.assertIsNotNone(task_name_pattern, "release task-name regex not found")
        release_regex = re.compile(task_name_pattern.group(1)[1:-1])

        def guard_would_fire(task_name: str) -> bool:
            lowered = task_name.lower()
            if not release_regex.match(lowered):
                return False
            if "benchmark" in lowered or "nonminified" in lowered:
                return False
            return True

        for real_release_task in (
            "assembleProductionRelease",
            "bundleProductionRelease",
            "assembleDevRelease",
        ):
            self.assertTrue(
                guard_would_fire(real_release_task),
                f"guard must still require signing for {real_release_task}",
            )

        for benchmark_carveout_task in (
            "assembleProductionBenchmarkRelease",
            "assembleDevNonMinifiedRelease",
        ):
            self.assertFalse(
                guard_would_fire(benchmark_carveout_task),
                f"guard must not require production signing for {benchmark_carveout_task}",
            )

    def test_ad_ids_and_secrets_are_not_hardcoded_in_tracked_sources(self) -> None:
        """Ad unit IDs, SDK key and VIP secrets must come from the private app.properties."""
        tracked = subprocess.run(
            ["git", "ls-files", "app/build.gradle", "app/src/main"],
            cwd=ROOT, check=True, capture_output=True, text=True,
        ).stdout.splitlines()
        google_sample_publisher = "ca-app-pub-3940256099942544"
        offenders = []
        for path in tracked:
            file = ROOT / path
            if file.suffix not in {".gradle", ".kt", ".java", ".xml"} or not file.is_file():
                continue
            for number, line in enumerate(file.read_text(encoding="utf-8").splitlines(), 1):
                for match in re.finditer(r"ca-app-pub-\d{16}", line):
                    if match.group(0) != google_sample_publisher:
                        offenders.append(f"{path}:{number}")
                if re.search(r'APPLOVIN_SDK_KEY\s*[:=]\s*"[A-Za-z0-9_-]{40,}"', line):
                    offenders.append(f"{path}:{number}")
        self.assertEqual([], offenders, f"Hardcoded real ad identifiers: {offenders}")

    def test_release_fails_fast_without_ad_configuration(self) -> None:
        build_script = (ROOT / "app" / "build.gradle").read_text(encoding="utf-8")
        for key in ("ADMOB_APP_ID", "ADMOB_REWARDED_ID", "ADMOB_TEST_DEVICE_IDS", "VIP_KEY_SECRET", "APPLOVIN_SDK_KEY"):
            self.assertRegex(build_script, rf"requiredReleaseAdKeys[\s\S]*'{key}'")
        self.assertIn("missingReleaseAdKeys", build_script)

    def test_test_devices_reach_both_debug_and_release(self) -> None:
        build_script = (ROOT / "app" / "build.gradle").read_text(encoding="utf-8")
        occurrences = build_script.count('"ADMOB_TEST_DEVICE_IDS"')
        self.assertGreaterEqual(occurrences, 2, "debug and release must both receive test-device hashes")

    def test_local_signing_files_are_ignored(self) -> None:
        for path in (
            "keystore.properties",
            "gradle.properties.bak",
            "private-release-key.jks",
            "private-release-key.keystore",
        ):
            ignored = subprocess.run(
                ["git", "check-ignore", "--quiet", path],
                cwd=ROOT,
                check=False,
            )
            self.assertEqual(0, ignored.returncode, f"Local signing file is not ignored: {path}")


if __name__ == "__main__":
    unittest.main()
