"""Tests of scripts/features.py: python3 -m unittest discover -s scripts -p 'features_test.py'"""

import importlib.util
import os
import unittest

spec = importlib.util.spec_from_file_location(
    "features", os.path.join(os.path.dirname(__file__), "features.py")
)
features = importlib.util.module_from_spec(spec)
spec.loader.exec_module(features)


def story_class(title, issue, *scenarios):
    tests = "\n".join(
        f'  @Test\n  @DisplayName({scenario})\n  void scenario{i}() {{}}\n'
        for i, scenario in enumerate(scenarios)
    )
    return f'@Story(value = "{title}", issue = {issue})\nclass SomeTests {{\n{tests}}}\n'


class Catalog(unittest.TestCase):
    def test_groups_story_classes_by_module_and_feature_with_their_issue(self):
        self.assertEqual(
            features.catalog(
                [
                    story_class("Eventos › Inscripción", 124, '"al agotarse los cupos se rechaza"'),
                    story_class("Accesos › Invitaciones", 120, '"se acepta con el mismo correo"'),
                ]
            ),
            [
                {
                    "module": "Accesos",
                    "feature": "Invitaciones",
                    "issues": [120],
                    "scenarios": ["se acepta con el mismo correo"],
                },
                {
                    "module": "Eventos",
                    "feature": "Inscripción",
                    "issues": [124],
                    "scenarios": ["al agotarse los cupos se rechaza"],
                },
            ],
        )

    def test_joins_the_classes_of_one_feature_and_reads_a_name_split_by_the_formatter(self):
        self.assertEqual(
            features.catalog(
                [
                    story_class("Eventos › Inscripción", 124, '"se inscribe"'),
                    story_class(
                        "Eventos › Inscripción",
                        124,
                        '"quien no tiene cuenta se inscribe "\n      + "con un \\"ticket\\""',
                    ),
                ]
            ),
            [
                {
                    "module": "Eventos",
                    "feature": "Inscripción",
                    "issues": [124],
                    "scenarios": ["se inscribe", 'quien no tiene cuenta se inscribe con un "ticket"'],
                }
            ],
        )

    def test_reads_a_class_that_cites_several_issues(self):
        self.assertEqual(
            features.catalog(
                [
                    story_class("Accesos › Niveles de los cargos", "{118, 119}", '"un cargo da su nivel"'),
                    story_class("Accesos › Niveles de los cargos", 119, '"un nivel en uso no se borra"'),
                ]
            )[0]["issues"],
            [118, 119],
        )

    def test_reads_the_story_of_each_nested_class_and_leaves_out_the_tests_outside_them(self):
        source = """
@SpringBootTest
class SharingIntegrationTests {
  @Test
  @DisplayName("se pregunta al proveedor antes de abrir la transacción")
  void technical() {
    String json = \"\"\"
        {"name": "}"}
        \"\"\";
  }

  @Nested
  @DisplayName("compartir")
  @Story(value = "Eventos › Compartir", issue = 121)
  class Share {
    @Test
    @DisplayName("un enlace de iglesia solo deja inscribirse a la iglesia")
    void churchLink() { char brace = '}'; }

    @Nested
    class Details {
      @Test
      @DisplayName("el enlace de un curso lleva al curso")
      void courseLink() {}
    }
  }

  @Nested
  @Story(value = "Eventos › Inscripción", issue = 124)
  class Register {
    @Test
    @DisplayName("al agotarse los cupos se rechaza")
    void full() {}
  }
}
"""
        self.assertEqual(
            features.catalog([source]),
            [
                {
                    "module": "Eventos",
                    "feature": "Compartir",
                    "issues": [121],
                    "scenarios": [
                        "un enlace de iglesia solo deja inscribirse a la iglesia",
                        "el enlace de un curso lleva al curso",
                    ],
                },
                {
                    "module": "Eventos",
                    "feature": "Inscripción",
                    "issues": [124],
                    "scenarios": ["al agotarse los cupos se rechaza"],
                },
            ],
        )

    def test_ignores_classes_that_are_not_stories(self):
        self.assertEqual(
            features.catalog(['class FooTests {\n  @Test\n  @DisplayName("x")\n  void x() {}\n}\n']),
            [],
        )


class Render(unittest.TestCase):
    SAMPLE = [
        {"module": "Eventos", "feature": "Inscripción", "issues": [124], "scenarios": ["a", "b"]},
        {"module": "Personas", "feature": "Estados", "issues": [126], "scenarios": ["c"]},
    ]

    def test_prints_a_tree_for_the_terminal(self):
        self.assertEqual(
            features.render(self.SAMPLE, markdown=False),
            "Eventos\n  Inscripción (#124)\n    - a\n    - b\n\nPersonas\n  Estados (#126)\n    - c\n",
        )

    def test_prints_the_same_tree_in_markdown(self):
        self.assertEqual(
            features.render(self.SAMPLE, markdown=True),
            "## Eventos\n\n### Inscripción (#124)\n\n- a\n- b\n\n"
            "## Personas\n\n### Estados (#126)\n\n- c\n",
        )


if __name__ == "__main__":
    unittest.main()
