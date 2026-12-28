import io
import runpy
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest.mock import Mock, call


check_pickaxe = runpy.run_path(str(Path(__file__).with_name("drive-jei-mekanism.py")))["check_pickaxe"]


class RecipeScreenTest(unittest.TestCase):
    def setUp(self):
        self.drive = Mock(run_id="probe")
        self.drive.key.return_value = {"screenAfter": "RecipesGui"}
        self.items = [
            {"kind": "item", "background": "jei:slot", "cell": cell,
             "item": "minecraft:diamond" if cell <= 2 else "minecraft:stick", "count": 1}
            for cell in (0, 1, 2, 4, 7)
        ]
        self.items.append({"kind": "item", "background": "jei:output_slot",
                           "item": "minecraft:diamond_pickaxe", "count": 1})
        self.frame = {"screen": "RecipesGui", "drawTruncated": False, "elements": self.items}
        self.drive.side_effect = [{"frames": 2}, self.frame]
        self.log = self.enterContext(redirect_stdout(io.StringIO()))

    def test_one_draw_after_the_key_and_frame_barrier_supplies_inputs_and_output(self):
        check_pickaxe(self.drive)
        self.assertEqual(self.drive.mock_calls, [
            call.key("r"), call("wait", "--frames", "2", "--timeout-ms", "5000"), call("infer"),
        ])

    def test_wrong_grid_is_reported_without_sampling_again(self):
        self.items[3]["cell"] = 5
        with self.assertRaisesRegex(RuntimeError, "pickaxe recipe"):
            check_pickaxe(self.drive)
        self.assertIn("(5, 'minecraft:stick', 1)", self.log.getvalue())
        self.assertIn("run=probe", self.log.getvalue())

    def test_missing_output_is_not_inferred_from_a_later_draw(self):
        self.items.pop()
        with self.assertRaisesRegex(RuntimeError, "pickaxe recipe"):
            check_pickaxe(self.drive)

    def test_truncated_draw_cannot_pass_even_when_all_expected_items_are_present(self):
        self.frame["drawTruncated"] = True
        with self.assertRaisesRegex(RuntimeError, "truncated"):
            check_pickaxe(self.drive)


if __name__ == "__main__":
    unittest.main()
