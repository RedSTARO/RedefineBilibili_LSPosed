"""Offline regression tests for launcher and ADB device validation."""

import subprocess
import unittest
from unittest.mock import patch

from check_startup import is_expected_launcher, main, main_exits, module_started
from pack_entry import HOST


ARGS = ["check_startup.py", "-s", "example:1111", "--apk", "test.apk"]


class StartupCheckTest(unittest.TestCase):
    def test_callback_matches_the_process_host_and_framework_not_release_numbers(self):
        marker = f"RedefineBili: module=test host={HOST} target=35 sdk=37 framework=NPatch/example"
        self.assertTrue(module_started(marker, HOST))
        self.assertFalse(module_started(marker, HOST + ".other"))
        self.assertFalse(module_started(marker.replace("NPatch/", "Other/"), HOST))
        self.assertFalse(module_started(marker.replace("target=", "\ntarget="), HOST))

    def test_original_package_resolves_both_flattened_launcher_forms(self):
        self.assertTrue(is_expected_launcher(f"{HOST}/.MainActivityV2", HOST))
        self.assertTrue(is_expected_launcher(f"{HOST}/{HOST}.MainActivityV2", HOST))

    def test_launcher_must_use_original_package_and_class(self):
        for component in (f"com.redstar.redefinebili.bili/{HOST}.MainActivityV2",
                          f"{HOST}/.AnotherActivity", "No activity found", ""):
            with self.subTest(component=component):
                self.assertFalse(is_expected_launcher(component, HOST))

    def test_exit_history_keeps_main_process_reason_and_distinguishes_reused_pids(self):
        history = f"""
        ApplicationExitInfo #0:
          timestamp=2026-12-18 14:22:56.171 pid=123 realUid=10420 user=0
          process={HOST} reason=1 (EXIT_SELF) subreason=0 (UNKNOWN) status=0
        ApplicationExitInfo #1:
          timestamp=2026-12-18 14:22:49.291 pid=345 realUid=10420 user=0
          process={HOST}:download reason=10 (USER REQUESTED) subreason=21 (FORCE STOP) status=0
        ApplicationExitInfo #2:
          timestamp=2026-12-18 14:10:04.415 pid=123 realUid=10420 user=0
          process={HOST} reason=1 (EXIT_SELF) subreason=0 (UNKNOWN) status=0
        """
        reason = "1 (EXIT_SELF) subreason=0 (UNKNOWN) status=0"
        self.assertEqual(main_exits(history, HOST), {
            ("2026-12-18 14:22:56.171", "123"): reason,
            ("2026-12-18 14:10:04.415", "123"): reason,
        })

    @patch("sys.argv", ARGS)
    @patch("check_startup.expected_apk_digest", return_value="a" * 64)
    @patch("check_startup.subprocess.run")
    def test_offline_device_is_reported_without_sending_shell_commands(self, run, _digest):
        run.return_value = subprocess.CompletedProcess([], 1, "", "error: device offline\n")
        with self.assertRaisesRegex(SystemExit, "example:1111 unavailable: error: device offline"):
            main()
        run.assert_called_once_with(["adb", "-s", "example:1111", "get-state"], capture_output=True,
                                    text=True, errors="replace", timeout=5)

    @patch("sys.argv", ARGS)
    @patch("check_startup.expected_apk_digest", return_value="a" * 64)
    @patch("check_startup.subprocess.run")
    def test_connection_probe_has_a_clear_timeout_error(self, run, _digest):
        run.side_effect = subprocess.TimeoutExpired("adb get-state", 5)
        with self.assertRaisesRegex(SystemExit, "get-state timed out after 5s on example:1111"):
            main()

    @patch("sys.argv", ARGS)
    @patch("check_startup.expected_apk_digest", return_value="a" * 64)
    @patch("check_startup.subprocess.run")
    def test_mismatch_never_stops_the_installed_same_package_app(self, run, _digest):
        path = f"/data/app/~~abcd==/{HOST}-abcd==/base.apk"
        run.side_effect = [subprocess.CompletedProcess([], 0, text + "\n", "") for text in (
            "device", "0", f"package:{path}", "b" * 64 + "  " + path,
        )]
        with self.assertRaisesRegex(SystemExit, "does not match --apk; no process was stopped"):
            main()
        self.assertEqual(run.call_count, 4)
        self.assertEqual(run.call_args.args[0][-2:], ["sha256sum", path])


if __name__ == "__main__":
    unittest.main()
