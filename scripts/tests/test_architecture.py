"""Regression checks for dependency enforcement, rather than the current application layout."""
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import check_architecture as architecture


class ArchitectureTest(unittest.TestCase):
    def test_runtime_includes_only_production_sources(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            for source in ("main", "test"):
                package = root / "agent-runtime/src" / source / "kotlin" / architecture.PACKAGE.replace(".", "/") / "core/ai"
                package.mkdir(parents=True)
                (package / "Runtime.kt").write_text(f"import {architecture.PACKAGE}.feature.agent.Bad", encoding="utf-8")
            dependencies, checked = architecture.scan(root)
            self.assertEqual(1, checked)
            self.assertTrue(architecture.assess(dependencies))

    def test_schedule_domain_module_enforces_domain_boundaries_on_production_sources_only(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            for source in ("main", "test"):
                package = root / "schedule-domain/src" / source / "kotlin" / architecture.PACKAGE.replace(".", "/") / "domain/schedule"
                package.mkdir(parents=True)
                (package / "Rules.kt").write_text(f"import {architecture.PACKAGE}.data.repository.BadRepo", encoding="utf-8")
            dependencies, checked = architecture.scan(root)
            self.assertEqual(1, checked)
            errors = architecture.assess(dependencies)
            self.assertTrue(any("domain -> data" in error for error in errors))

    def scan_alias_fixture(self, references):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            base = root / "app/src/main/java" / architecture.PACKAGE.replace('.', '/')
            base.mkdir(parents=True)
            (base / "Compat.kt").write_text(
                'typealias Screen = com.xiaomanjun.sleepdownschedule.feature.home.Screen\n'
                'typealias Chained = com.xiaomanjun.sleepdownschedule.Screen\n'
                'typealias Model = com.xiaomanjun.sleepdownschedule.model.Value\n'
                'typealias Loop = com.xiaomanjun.sleepdownschedule.Loop\n', encoding="utf-8")
            (base / "core").mkdir()
            (base / "core/Sample.kt").write_text(references, encoding="utf-8")
            return architecture.scan(root)[0]

    def test_root_alias_import_and_qualified_usage_cannot_hide_a_feature_dependency(self):
        for reference in ['import com.xiaomanjun.sleepdownschedule.Screen as Renamed',
                          'val screen: com.xiaomanjun.sleepdownschedule.Chained? = null']:
            with self.subTest(reference=reference):
                errors = architecture.assess(self.scan_alias_fixture(reference))
                self.assertTrue(any('core -> feature.home' in error for error in errors))

    def test_root_wildcard_resolves_used_aliases_and_alias_chains(self):
        deps = self.scan_alias_fixture('import com.xiaomanjun.sleepdownschedule.*\nval screen: Chained? = null')
        self.assertEqual({"feature.home"}, {item.target for item in deps if item.source == "core"})

    def test_unused_aliases_and_masked_names_do_not_add_dependencies(self):
        deps = self.scan_alias_fixture('import com.xiaomanjun.sleepdownschedule.*\n'
            '// Screen Chained\nval name = "Screen"\nval data: Model? = null')
        self.assertEqual({"model"}, {item.target for item in deps if item.source == "core"})
        self.assertEqual([], architecture.assess(deps))

    def test_cyclic_aliases_terminate_without_inventing_a_target(self):
        deps = self.scan_alias_fixture('import com.xiaomanjun.sleepdownschedule.Loop\nval value: Loop? = null')
        self.assertEqual([], [item for item in deps if item.source == "core"])

    def test_published_root_types_resolve_to_their_own_layers(self):
        for name, target in architecture.ROOT_TYPES.items():
            for reference in (f"import {architecture.PACKAGE}.{name} as Bound",
                              f"import {architecture.PACKAGE}.*\nval bound: {name}? = null"):
                with self.subTest(reference=reference):
                    refs = self.scan_alias_fixture(reference)
                    self.assertIn(f"core -> {target}", architecture.assess(refs)[0])

    def test_root_database_cannot_depend_on_widget_feature(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            folder = root / "app/src/main/java" / architecture.PACKAGE.replace('.', '/')
            folder.mkdir(parents=True)
            (folder / "AppDatabase.kt").write_text(
                f"import {architecture.PACKAGE}.feature.widget.WidgetAppearanceDao",
                encoding="utf-8")
            self.assertIn("data -> feature.widget", architecture.assess(architecture.scan(root)[0])[0])

    def test_application_owner_cannot_be_used_from_a_feature(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            folder = root / "app/src/main/java" / architecture.PACKAGE.replace('.', '/') / "feature/home"
            folder.mkdir(parents=True)
            (folder / "Screen.kt").write_text(
                f"import {architecture.PACKAGE}.*\nval app = context.applicationContext as CourseScheduleApp",
                encoding="utf-8")
            self.assertIn("feature.home -> app", architecture.assess(architecture.scan(root)[0])[0])

    def dependency(self, source, target, path="sample.kt"):
        return architecture.Dependency(path, 3, source, target)

    def test_shared_layers_cannot_reference_features_or_persistence_from_domain(self):
        for source, target in [("core", "feature.home"), ("data", "feature.agent"),
                               ("domain", "data"), ("model", "domain"), ("platform", "app")]:
            with self.subTest(source=source, target=target):
                self.assertTrue(architecture.assess([self.dependency(source, target)]))

    def test_feature_to_app_is_rejected(self):
        self.assertIn("Forbidden dependency", architecture.assess([self.dependency("feature.home", "app")])[0])

    def test_components_consume_glass_and_foundation_in_one_direction(self):
        chain = [self.dependency("feature.home", "ui"), self.dependency("ui", "glass"),
                 self.dependency("glass", "core"), self.dependency("ui", "core")]
        self.assertEqual([], architecture.assess(chain))
        for entry in chain:
            with self.subTest(entry=entry):
                self.assertTrue(architecture.assess([self.dependency(entry.target, entry.source)]))

    def test_renderer_cannot_reference_a_control_even_without_a_cycle(self):
        self.assertTrue(architecture.assess([self.dependency("glass", "ui")]))

    def test_three_feature_cycle_is_rejected(self):
        dependencies = [self.dependency("feature.one", "feature.two"),
                        self.dependency("feature.two", "feature.three"),
                        self.dependency("feature.three", "feature.one")]
        self.assertEqual(3, len(architecture.cyclic_edges(dependencies)))
        self.assertEqual(3, len(architecture.assess(dependencies)))

    def test_acyclic_feature_dependency_is_allowed(self):
        self.assertEqual([], architecture.assess([self.dependency("feature.one", "feature.two")]))

    def test_assistant_and_importer_share_runtime_through_a_draft_adapter(self):
        self.assertEqual([], architecture.assess([
            self.dependency("feature.draftrevision", "feature.agent"),
            self.dependency("feature.draftrevision", "feature.importing"),
            self.dependency("feature.agent", "feature.ai"),
            self.dependency("feature.importing", "feature.ai")]))
        for source, target in (("agent", "importing"), ("importing", "agent"),
                               ("ai", "agent"), ("ai", "importing"), ("ai", "draftrevision")):
            with self.subTest(source=source, target=target):
                self.assertTrue(architecture.assess([self.dependency("feature." + source, "feature." + target)]))

    def test_ai_sibling_cycles_are_visible_without_linking_unrelated_home_groups(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            base = root / "app/src/main/java" / architecture.PACKAGE.replace(".", "/")
            for group in ("feature/ai/model", "feature/ai/transport", "app/ui/home/scene"):
                (base / group).mkdir(parents=True)
            ai = f"{architecture.PACKAGE}.feature.ai"
            (base / "app/ui/home/scene/Host.kt").write_text(f"import {ai}.transport.*", encoding="utf-8")
            (base / "feature/ai/transport/Request.kt").write_text(f"import {ai}.model.Options", encoding="utf-8")
            dependencies = architecture.scan(root)[0]
            self.assertEqual([], architecture.assess(dependencies))
            self.assertNotIn(("app.ui.home.scene", "feature.ai.transport"),
                             {(edge.source, edge.target) for edge in dependencies})
            (base / "feature/ai/model/Options.kt").write_text(
                f"val request: {ai}.transport.Request? = null", encoding="utf-8")
            model, transport = "feature.ai.model", "feature.ai.transport"
            self.assertEqual({(model, transport), (transport, model)},
                             architecture.cyclic_edges(architecture.scan(root)[0]))

    def test_home_groups_allow_shared_host_types_but_detect_sibling_cycles(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            base = root / "app/src/main/java" / architecture.PACKAGE.replace(".", "/") / "app/ui"
            ui = f"{architecture.PACKAGE}.app.ui"
            for group in ("page", "schedule", "scene"):
                (base / "home" / group).mkdir(parents=True)
            (base / "Host.kt").write_text(f"import {ui}.home.page.Page", encoding="utf-8")
            (base / "home/page/Page.kt").write_text(
                f"import {ui}.Screen\nimport {ui}.home.schedule.Picker", encoding="utf-8")
            (base / "home/schedule/Picker.kt").write_text(
                f"import {ui}.home.scene.*", encoding="utf-8")
            self.assertEqual([], architecture.assess(architecture.scan(root)[0]))
            (base / "home/scene/Frames.kt").write_text(
                f"val picker: {ui}.home.schedule.Picker? = null", encoding="utf-8")
            schedule, scene = "app.ui.home.schedule", "app.ui.home.scene"
            self.assertEqual({(schedule, scene), (scene, schedule)},
                             architecture.cyclic_edges(architecture.scan(root)[0]))

    def package_cycles(self, files):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            base = root / "app/src/main/java" / architecture.PACKAGE.replace(".", "/")
            for name, content in files.items():
                path = base / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(content.replace("PKG", architecture.PACKAGE), encoding="utf-8")
            return architecture.cyclic_edges(architecture.scan(root)[0])

    def test_nested_siblings_include_wildcards_qualified_calls_and_root_aliases(self):
        edges = self.package_cycles({
            "Aliases.kt": "typealias Week = PKG.feature.home.week.layout.Grid",
            "feature/home/week/layout/Grid.kt": "import PKG.feature.home.overlay.*",
            "feature/home/overlay/Card.kt": "import PKG.*\nval card: Week? = null",
            "core/legal/Consent.kt": "val current = PKG.core.remoteconfig.Config.state.value",
            "core/remoteconfig/Config.kt": "import PKG.core.legal.Consent as Permission",
        })
        self.assertEqual({
            ("feature.home.week", "feature.home.overlay"), ("feature.home.overlay", "feature.home.week"),
            ("core.legal", "core.remoteconfig"), ("core.remoteconfig", "core.legal"),
        }, edges)

    def test_three_ui_packages_form_a_cycle_without_direct_reciprocal_imports(self):
        edges = self.package_cycles({
            "ui/controls/Button.kt": "import PKG.ui.settings.LocalTheme",
            "ui/settings/Theme.kt": "import PKG.ui.scaffold.layout.*",
            "ui/scaffold/layout/Detail.kt": "fun draw() = PKG.ui.controls.button()",
            "ui/debug/Debug.kt": "import PKG.ui.controls.button",
        })
        self.assertEqual({("ui.controls", "ui.settings"), ("ui.settings", "ui.scaffold"),
                          ("ui.scaffold", "ui.controls")}, edges)

    def test_import_adapter_cannot_cycle_back_through_the_host(self):
        host, adapter = "feature.importing", "feature.importing.shiguang"
        files = {
            "feature/importing/Import.kt": "import PKG.feature.importing.shiguang.Bridge",
            "feature/importing/shiguang/Bridge.kt": "import PKG.feature.importing.*",
        }
        self.assertEqual({(host, adapter), (adapter, host)}, self.package_cycles(files))
        files["feature/importing/shiguang/Bridge.kt"] = (
            "import PKG.feature.importing.shiguang.State.Ready\n"
            "val text = \"PKG.feature.importing.fromJson\" // PKG.feature.importing.Legacy")
        self.assertFalse(self.package_cycles(files))

    def test_only_edges_inside_cycle_are_reported(self):
        deps = [self.dependency("app", "feature.one"), self.dependency("feature.one", "feature.two"),
                self.dependency("feature.two", "feature.one"), self.dependency("feature.two", "ui")]
        self.assertEqual({("feature.one", "feature.two"), ("feature.two", "feature.one")},
                         architecture.cyclic_edges(deps))

    def test_wildcard_component_import_in_core_is_rejected(self):
        refs = self.scan_alias_fixture("import com.xiaomanjun.sleepdownschedule.ui.settings.*")
        self.assertIn("core -> ui", architecture.assess(refs)[0])

    def test_only_rendering_layers_own_raw_backdrop_creation_and_drawing(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            base = root / "app/src/main/java" / architecture.PACKAGE.replace('.', '/')
            for area in ("feature/home", "ui", "glass", "backdrop"):
                folder = base / area
                folder.mkdir(parents=True)
                for index, code in enumerate([
                    "val layer = LayerBackdrop(layer)",
                    "val layer = rememberLayerBackdrop { drawContent() }",
                    "Modifier.drawBackdrop(source)",
                    "import com.sleepdown.backdrop.drawBackdrop as raw\nModifier.raw(source)",
                    "fun display(layer: LayerBackdrop) = rememberGlassLayerBackdrop() // drawBackdrop()",
                ]):
                    (folder / f"Sample{index}.kt").write_text(code, encoding="utf-8")
            violations = architecture.forbidden_dependencies(architecture.scan(root)[0])
            self.assertEqual({((base / area / f"Sample{i}.kt").relative_to(root).as_posix(), "sleepdown.backdrop")
                              for area in ("feature/home", "ui") for i in range(4)}, violations)

    def test_visual_effects_are_peers_with_no_device_or_sibling_dependency(self):
        for effect, sibling in (("glow", "glass"), ("glass", "glow")):
            with self.subTest(effect=effect):
                self.assertEqual([], architecture.assess([
                    self.dependency("app", effect), self.dependency("ui", effect),
                    self.dependency(effect, "backdrop"), self.dependency(effect, "core")]))
                for target in (sibling, "platform", "ui", "app", "feature.home", "data"):
                    self.assertTrue(architecture.assess([self.dependency(effect, target)]))
                for source in ("core", "model", "domain", "data", "platform"):
                    self.assertTrue(architecture.assess([self.dependency(source, effect)]))

    def test_sampling_has_no_dependency_on_effects_or_hosts(self):
        for target in ("glass", "glow", "platform", "app", "feature.home", "ui", "data", "transition"):
            self.assertTrue(architecture.assess([self.dependency("backdrop", target)]))
        self.assertEqual([], architecture.assess([
            self.dependency("glass", "backdrop"), self.dependency("backdrop", "core")]))

    def test_all_core_paths_exclude_glass(self):
        for area in ("ui", "performance", "wallpaper"):
            with self.subTest(area=area):
                path = f"app/src/main/java/{architecture.PACKAGE.replace('.', '/')}/core/{area}/Sample.kt"
                self.assertTrue(architecture.assess([self.dependency("core", "glass", path)]))

    def test_literals_and_nested_comments_are_masked_without_changing_line_numbers(self):
        sample = '\n'.join(['// com.xiaomanjun.sleepdownschedule.app.Fake',
            '/* outer /* nested */ com.xiaomanjun.sleepdownschedule.app.Fake */',
            'val text = "https://example.com/com.xiaomanjun.sleepdownschedule.app.Fake"',
            'val raw = """com.xiaomanjun.sleepdownschedule.feature.home.Fake"""',
            'import com.xiaomanjun.sleepdownschedule.domain.schedule.Real as Alias'])
        code = architecture.code_only(sample)
        matches = list(architecture.REFERENCE.finditer(code))
        self.assertEqual(1, len(matches))
        self.assertEqual(5, code.count('\n', 0, matches[0].start()) + 1)
        self.assertEqual(len(sample), len(code))

    def test_scan_covers_build_type_java_and_kotlin_sources_but_excludes_tests(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            for source_set, language, extension in [("main", "java", "kt"), ("debug", "java", "java"),
                                                    ("release", "kotlin", "kt"), ("test", "java", "kt")]:
                path = root / "app/src" / source_set / language / architecture.PACKAGE.replace('.', '/') / "core" / f"Sample.{extension}"
                path.parent.mkdir(parents=True)
                path.write_text('import com.xiaomanjun.sleepdownschedule.feature.home.*\n'
                                'val direct = com.xiaomanjun.sleepdownschedule.app.state.Value\n', encoding="utf-8")
            dependencies, checked = architecture.scan(root)
            self.assertEqual(3, checked)
            self.assertEqual(6, len(dependencies))
            self.assertEqual({"app", "feature.home"}, {item.target for item in dependencies})

    def test_domain_core_and_visual_effect_extra_invariants(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            base = root / "app/src/main/java" / architecture.PACKAGE.replace('.', '/')
            fixtures = {
                "domain/schedule/Rule.kt": "import androidx.compose.runtime.Immutable\n@Immutable data class Rule(val id: Int)",
                "core/ui/designsystem/Menu.kt": "import com.itos.coui.menu.Menu\nfun show() = Unit",
                "glow/EffectPrefs.kt": "fun load(ctx: Any) = ctx.getSharedPreferences(\"p\", 0)",
                "glass/GlassPrefs.kt": "fun load(ctx: Any) = ctx.getSharedPreferences(\"p\", 0)",
                "ui/controls/Allowed.kt": "import com.itos.coui.menu.Menu\nfun ok() = Unit",
            }
            for name, content in fixtures.items():
                path = base / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(content, encoding="utf-8")
            violations = architecture.forbidden_dependencies(architecture.scan(root)[0])
            expected = {
                ((base / "domain/schedule/Rule.kt").relative_to(root).as_posix(), "android.platform"),
                ((base / "core/ui/designsystem/Menu.kt").relative_to(root).as_posix(), "coui.kit"),
                ((base / "glow/EffectPrefs.kt").relative_to(root).as_posix(), "android.preferences"),
                ((base / "glass/GlassPrefs.kt").relative_to(root).as_posix(), "android.preferences"),
            }
            self.assertEqual(expected, violations)

    def test_repository_has_no_root_wildcards_or_retired_compat_facades(self):
        pkg_root = architecture.ROOT / "app/src/main/java" / architecture.PACKAGE.replace('.', '/')
        compat = sorted(p.name for p in pkg_root.glob("*Compat.kt"))
        self.assertEqual([], compat)
        wildcards = [
            p.relative_to(pkg_root).as_posix()
            for p in sorted(pkg_root.rglob("*.kt"))
            if architecture.ROOT_WILDCARD.search(architecture.code_only(p.read_text(encoding="utf-8")))
        ]
        self.assertEqual([], wildcards)

    def test_root_entrypoints_and_top_level_functions_are_indexed_and_catch_reverse_cycles(self):
        with TemporaryDirectory(dir=architecture.ROOT) as temporary:
            root = Path(temporary)
            base = root / "app/src/main/java" / architecture.PACKAGE.replace(".", "/")
            (base / "feature/importing").mkdir(parents=True)
            (base / "feature/settings").mkdir(parents=True)
            (base / "AiImportForegroundService.kt").write_text(
                f"import {architecture.PACKAGE}.feature.importing.Manager\n"
                "class AiImportForegroundService {\n"
                "    fun run() { val localVar = 1; Manager.launch() }\n"
                "}\n",
                encoding="utf-8",
            )
            (base / "MainActivity.kt").write_text(
                "class MainActivity {\n"
                "    private fun helper() { val glow = true }\n"
                "}\n"
                "fun CourseScheduleTheme() = Unit\n"
                "internal fun android.view.Window.applyAppThemeSurface(dark: Boolean) = Unit\n"
                "private fun internalOnly() = Unit\n",
                encoding="utf-8",
            )
            (base / "feature/importing/Manager.kt").write_text(
                f"import {architecture.PACKAGE}.AiImportForegroundService\n"
                "object Manager { fun launch() = AiImportForegroundService() }\n",
                encoding="utf-8",
            )
            (base / "feature/settings/Page.kt").write_text(
                f"import {architecture.PACKAGE}.CourseScheduleTheme\n"
                f"import {architecture.PACKAGE}.applyAppThemeSurface\n"
                "fun show() = CourseScheduleTheme()\n",
                encoding="utf-8",
            )
            deps, checked = architecture.scan(root)
            self.assertEqual(4, checked)
            forbidden = architecture.forbidden_dependencies(deps)
            self.assertTrue(any(p.endswith("Manager.kt") and t == "app" for p, t in forbidden))
            self.assertTrue(any(p.endswith("Page.kt") and t == "app" for p, t in forbidden))
            cycles = architecture.cyclic_edges(deps)
            self.assertIn(("app", "feature.importing"), cycles)
            self.assertIn(("feature.importing", "app"), cycles)
            # Local variables inside functions and private helpers are not indexed as public root symbols.
            decls = architecture.top_level_declarations(
                architecture.code_only((base / "MainActivity.kt").read_text(encoding="utf-8"))
            )
            self.assertIn("MainActivity", decls)
            self.assertIn("CourseScheduleTheme", decls)
            self.assertIn("applyAppThemeSurface", decls)
            self.assertNotIn("glow", decls)
            self.assertNotIn("internalOnly", decls)

if __name__ == '__main__':
    unittest.main()
