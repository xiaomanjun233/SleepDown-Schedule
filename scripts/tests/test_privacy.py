"""Check the shipped policy and Android backup boundaries without contacting any service."""
from html.parser import HTMLParser
from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"


class PolicyPage(HTMLParser):
    def __init__(self):
        super().__init__()
        self.sections = {}
        self.current = None

    def handle_starttag(self, tag, attrs):
        if tag == "article":
            self.current = dict(attrs).get("id")
            self.sections[self.current] = []

    def handle_endtag(self, tag):
        if tag == "article":
            self.current = None
        elif tag == "h3":
            self.handle_data("。")

    def handle_data(self, data):
        if self.current:
            self.sections[self.current].append(data)


class PrivacyTests(unittest.TestCase):
    def test_website_and_app_disclose_the_same_policy(self):
        html = (ROOT / "sleepdown-site/privacy.html").read_text(encoding="utf-8")
        page = PolicyPage()
        page.feed(html)
        strings = {item.get("name"): item.text for item in ET.parse(RES / "values/legal.xml").getroot()}
        self.assertIn(strings["privacy_meta"], html)
        version = re.search(r"版本\s+([\d.]+)", strings["privacy_meta"])[1]
        english = ET.parse(RES / "values-en/legal.xml").find("string[@name='privacy_meta']")
        self.assertEqual(version, re.search(r"Version\s+([\d.]+)", english.text)[1])
        numbers = {key.split("_")[2] for key in strings if key.startswith("privacy_section_")}
        self.assertEqual(set(page.sections), {"sec-" + n for n in numbers})
        for n in numbers:
            with self.subTest(section=n):
                app = strings[f"privacy_section_{n}_title"] + strings[f"privacy_section_{n}_body"]
                site = "".join(page.sections["sec-" + n])
                self.assertEqual("".join(app.replace(r"\n", "").split()), "".join(site.split()))

    def test_cloud_and_device_transfer_only_include_portable_preferences(self):
        application = ET.parse(RES.parent / "AndroidManifest.xml").find("application")
        android = "{http://schemas.android.com/apk/res/android}"
        self.assertEqual(application.get(android + "fullBackupContent"), "@xml/backup_rules")
        self.assertEqual(application.get(android + "dataExtractionRules"), "@xml/data_extraction_rules")
        portable = {"app_language.xml", "app_icon_preferences.xml", "app_material_preferences.xml",
                    "glow_material_preferences.xml", "visual_effects.xml"}
        legacy = ET.parse(RES / "xml/backup_rules.xml").getroot()
        modern = ET.parse(RES / "xml/data_extraction_rules.xml")
        for policy in (legacy, modern.find("cloud-backup"), modern.find("device-transfer")):
            with self.subTest(policy=policy.tag):
                included = {(node.get("domain"), node.get("path")) for node in policy.findall("include")}
                self.assertEqual({("sharedpref", name) for name in portable}, included)
