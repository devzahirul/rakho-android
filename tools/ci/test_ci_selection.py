"""Which device tests, emulators and jobs CI runs: a mistake here would skip tests silently."""

import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import ci_passed  # noqa: E402
import device_tests  # noqa: E402
import needs_emulators  # noqa: E402


class DeviceTestParts(unittest.TestCase):
    def test_every_class_in_the_repository_is_in_one_part(self):
        self.assertEqual(device_tests.main(["check"]), 0)

    def test_parts_add_up_to_everything(self):
        self.assertEqual(device_tests.classes("1") + device_tests.classes("2"), device_tests.classes())

    def test_forgotten_stale_and_duplicate_classes_are_reported(self):
        found = device_tests.problems(["a.Kept", "a.Gone", "a.Kept"], {"a.Kept", "a.New"})
        self.assertEqual(len(found), 3)
        self.assertIn("a.New is in no part", found[0])

    def test_helpers_without_tests_are_not_test_classes(self):
        with tempfile.TemporaryDirectory() as tmp:
            src = pathlib.Path(tmp, "app/src/androidTest/kotlin/app/rakho")
            src.mkdir(parents=True)
            (src / "Helper.kt").write_text("package app.rakho\nobject Helper\n")
            (src / "RealTest.kt").write_text("package app.rakho\nclass RealTest {\n    @Test\n    fun a() {}\n}\n")
            self.assertEqual(device_tests.declared(pathlib.Path(tmp)), {"app.rakho.RealTest"})

    def test_an_unknown_part_is_an_error_not_an_empty_list(self):
        self.assertEqual(device_tests.main(["classes", "3"]), 2)


class NeedsEmulators(unittest.TestCase):
    def test_documents_design_and_jvm_tests_do_not(self):
        paths = ["docs/ci-cd.md", "README.md", "design/Source/render.cjs", "package.json", "app/src/test/screenshots/a.png"]
        self.assertFalse(needs_emulators.needed(paths))

    def test_anything_that_can_reach_the_device_does(self):
        for path in [
            "app/src/main/kotlin/app/rakho/AppGraph.kt", "app/src/androidTest/kotlin/app/rakho/AppSmokeTest.kt",
            "gradle/libs.versions.toml", "tools/fixture/requirements.txt", "tools/ci/emulator_export.sh",
            ".github/workflows/ci.yml", "media/README.md", "something-new",
        ]:
            self.assertTrue(needs_emulators.needed(["docs/ci-cd.md", path]), path)

    def test_no_paths_means_yes(self):
        self.assertTrue(needs_emulators.needed([]))


class CiPassed(unittest.TestCase):
    def needs(self, emulators="true", **results):
        jobs = {"changes": "success", "unit": "success", "e2e": "success", "android17": "success", "shrunk": "success", "dependency-review": "success"}
        jobs.update({k.replace("_", "-"): v for k, v in results.items()})
        return {j: {"result": r, "outputs": {"emulators": emulators} if j == "changes" else {}} for j, r in jobs.items()}

    def test_all_green(self):
        self.assertEqual(ci_passed.problems(self.needs()), [])
        self.assertEqual(ci_passed.problems(self.needs(dependency_review="skipped")), [])

    def test_emulators_may_be_skipped_only_when_not_needed(self):
        self.assertEqual(ci_passed.problems(self.needs("false", e2e="skipped", android17="skipped", shrunk="skipped")), [])
        self.assertEqual(ci_passed.problems(self.needs("true", e2e="skipped")), ["e2e: skipped"])

    def test_any_failure_cancellation_or_other_skip_fails(self):
        for result in ("failure", "cancelled", "skipped"):
            self.assertEqual(ci_passed.problems(self.needs("false", unit=result)), [f"unit: {result}"])
        self.assertEqual(ci_passed.problems(self.needs("false", e2e="failure")), ["e2e: failure"])

    def test_when_changes_itself_failed_nothing_may_be_skipped(self):
        needs = self.needs(changes="failure", e2e="skipped")
        needs["changes"]["outputs"] = {}
        self.assertEqual(ci_passed.problems(needs), ["changes: failure", "e2e: skipped"])


if __name__ == "__main__":
    unittest.main()
