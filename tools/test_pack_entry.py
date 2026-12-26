"""Offline regression coverage for the official-package manifest and loader policy."""

import base64
import json
import unittest
from unittest.mock import Mock

from pack_entry import (BOOTSTRAP_FACTORY, Builder, DEFAULT_PROFILE, HOST, HOST_FACTORY, LABEL, PROFILES,
                        verify_config, verify_official_manifest)


class ProfileTest(unittest.TestCase):
    def setUp(self):
        self.profile = PROFILES[DEFAULT_PROFILE]
        self.config = {
            "newPackage": HOST, "sigBypassLevel": 0,
            "appComponentFactory": HOST_FACTORY, "lspConfig": {"sigBypassLevel": 0},
            **dict.fromkeys(("debuggable", "useManager", "outputLog", "injectProvider", "useMicroG",
                             "overrideVersionCode", "overrideTargetSdk", "usesCleartextTraffic", "hideLibs"), False),
        }
        self.host = [
            ("", "manifest", {"package": HOST, "versionCode": "42"}),
            ("manifest", "uses-sdk", {"minSdkVersion": "24", "targetSdkVersion": "35"}),
            ("manifest", "permission", {"name": HOST + ".LOCAL"}),
            ("manifest", "application", {"appComponentFactory": HOST_FACTORY,
                                         "label": "Bilibili", "name": HOST + ".HiltApplication"}),
            ("application", "provider", {"name": "example.Provider", "authorities": "example.bili.files",
                                         "exported": "false", "permission": HOST + ".LOCAL"}),
            ("application", "activity", {"name": HOST + ".MainActivityV2", "taskAffinity": HOST}),
            ("activity", "intent-filter", {}),
            ("intent-filter", "action", {"name": "android.intent.action.MAIN"}),
        ]
        self.stage = list(self.host)
        self.change_node(self.stage, 1, minSdkVersion="28")
        self.change_node(self.stage, 3, appComponentFactory=BOOTSTRAP_FACTORY, label=LABEL, debuggable="false")
        self.stage += [
            ("application", "meta-data", {"name": name, "value": value})
            for name, value in {
                "xposedmodule": "true", "xposeddescription": "NPatch Embed LoadedModule",
                "xposedminversion": "93", "npatch": base64.b64encode(json.dumps(self.config).encode()).decode(),
            }.items()
        ]

    @staticmethod
    def change_node(nodes, index, **attrs):
        parent, tag, old = nodes[index]
        nodes[index] = (parent, tag, old | attrs)

    def test_only_official_package_can_be_built(self):
        self.assertEqual(set(PROFILES), {"official-original"})
        self.assertEqual(self.profile.target, HOST)

    def test_match_package_and_launcher_independently_of_build_number(self):
        builder = Mock()
        for metadata in ("versionCode='1' versionName='preview'", "versionCode='123456789' versionName=''", ""):
            info = f"package: name='{HOST}' {metadata}\nlaunchable-activity: name='{HOST}.MainActivityV2'"
            builder.badging.return_value = info
            self.assertEqual(Builder.check_apk(builder, None, "host", self.profile), info)
        for info in (f"package: name='{HOST}'", "package: name='other.app'"):
            builder.badging.return_value = info
            with self.assertRaises(SystemExit):
                Builder.check_apk(builder, None, "host", self.profile)

    def test_loader_must_keep_package_and_disable_signature_bypass(self):
        verify_config(self.config, self.profile)
        for changes in (
            {"newPackage": "com.redstar.redefinebili.bili"}, {"sigBypassLevel": 4},
            {"sigBypassLevel": False}, {"lspConfig": {"sigBypassLevel": 1}}, {"lspConfig": {}},
            {"hideLibs": True}, {"originalSignature": "not-allowed"}, {"useManager": True},
        ):
            with self.subTest(changes=changes), self.assertRaises(SystemExit):
                verify_config(self.config | changes, self.profile)

    def test_manifest_allows_only_bootstrap_and_label(self):
        verify_official_manifest(self.host, self.stage, self.stage, self.config)
        for index, changes in (
            (0, {"package": "example.other"}), (0, {"versionCode": "999"}), (1, {"targetSdkVersion": "37"}),
            (2, {"name": "example.LOCAL"}), (3, {"appComponentFactory": HOST_FACTORY}),
            (4, {"authorities": "example.other.files"}), (4, {"exported": "true"}),
            (5, {"taskAffinity": "example.other"}),
        ):
            with self.subTest(changes=changes), self.assertRaises(SystemExit):
                staged = list(self.stage)
                self.change_node(staged, index, **changes)
                verify_official_manifest(self.host, staged, staged, self.config)

    def test_manifest_matches_stage_and_embedded_config(self):
        with self.assertRaisesRegex(SystemExit, "Signing"):
            verify_official_manifest(self.host, self.stage, self.stage[:-1], self.config)
        with self.assertRaisesRegex(SystemExit, "configs differ"):
            verify_official_manifest(self.host, self.stage, self.stage, self.config | {"hideLibs": True})
        extra = self.stage + [self.stage[-1]]
        with self.assertRaisesRegex(SystemExit, "Unexpected bootstrap metadata"):
            verify_official_manifest(self.host, extra, extra, self.config)


if __name__ == "__main__":
    unittest.main()
