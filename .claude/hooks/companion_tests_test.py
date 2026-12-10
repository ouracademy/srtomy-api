import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location("companion", pathlib.Path(__file__).with_name("companion-tests.py"))
companion = importlib.util.module_from_spec(spec)
spec.loader.exec_module(companion)

MAIN = "src/main/java/a/"
TEST = "src/test/java/a/"


class TestsToRun(unittest.TestCase):
    def test_the_changed_tests_and_the_tests_named_after_a_changed_class(self):
        changed = [MAIN + "Foo.java", TEST + "BarTests.java"]
        existing = [TEST + "FooTests.java", TEST + "FooHandlerTests.java", TEST + "OtherTests.java"]
        self.assertEqual(companion.to_run(changed, existing), ["BarTests", "FooTests"])

    def test_leaves_out_what_needs_a_database_and_what_is_not_a_test(self):
        changed = [MAIN + "Foo.java", TEST + "BarIntegrationTests.java", TEST + "BazSmokeTests.java", TEST + "Fixtures.java"]
        existing = [TEST + "FooIntegrationTests.java"]
        self.assertEqual(companion.to_run(changed, existing), [])


if __name__ == "__main__":
    unittest.main()
