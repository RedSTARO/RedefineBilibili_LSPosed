"""Offline checks for the release manifest allowlist."""

import unittest
import xml.etree.ElementTree as ET

from check_module import ACTIVITY, ALIAS, LOCAL_PERMISSION, PACKAGE, check_components, manifest_tree


def manifest():
    doc = ET.Element('manifest')
    ET.SubElement(doc, 'permission', name=LOCAL_PERMISSION, protectionLevel='0x00000002')
    ET.SubElement(doc, 'uses-permission', name=LOCAL_PERMISSION)
    app = ET.SubElement(doc, 'application', allowBackup='false')
    activity = ET.SubElement(app, 'activity', name=ACTIVITY, exported='true')
    alias = ET.SubElement(app, 'activity-alias', name=ALIAS, targetActivity=ACTIVITY, enabled='true', exported='true')
    for entry, action, category in (
        (activity, 'android.intent.action.MAIN', 'de.robv.android.xposed.category.MODULE_SETTINGS'),
        (activity, 'com.redstar.lsposed.action.MODULE_SETTINGS', 'android.intent.category.DEFAULT'),
        (alias, 'android.intent.action.MAIN', 'android.intent.category.LAUNCHER'),
    ):
        intent = ET.SubElement(entry, 'intent-filter')
        ET.SubElement(intent, 'action', name=action)
        ET.SubElement(intent, 'category', name=category)
    ET.SubElement(activity, 'meta-data', name='com.redstar.lsposed.API', value='1')
    ET.SubElement(app, 'provider', name=PACKAGE + '.SettingsProvider', exported='true',
                  authorities=PACKAGE + '.redstar.settings')
    host = ET.SubElement(app, 'provider', name=PACKAGE + '.HostProvider', exported='false', authorities=PACKAGE + '.host')
    ET.SubElement(host, 'grant-uri-permission', path='/snapshot')
    return doc


class CheckModuleTest(unittest.TestCase):
    def test_alias_and_settings_provider_are_distinct(self):
        check_components(manifest())

    def test_changes_to_access_controls_and_protocol_are_rejected(self):
        for path, key, value in (
            ('permission', 'protectionLevel', 'normal'),
            ('uses-permission', 'name', 'android.permission.INTERNET'),
            ('application', 'allowBackup', 'true'),
            ('application/activity/meta-data', 'value', '2'),
            ('application/activity-alias', 'targetActivity', 'other'),
            ('application/activity-alias/intent-filter/category', 'name', 'other'),
            ('application/provider[2]', 'exported', 'true'),
            ('application/provider[2]', 'grantUriPermissions', 'true'),
            ('application/provider[2]/grant-uri-permission', 'path', '/'),
        ):
            with self.subTest(path=path, key=key), self.assertRaises(SystemExit):
                doc = manifest()
                doc.find(path).set(key, value)
                check_components(doc)

    def test_extra_components_are_rejected(self):
        for tag in ('provider', 'receiver', 'activity', 'activity-alias', 'service'):
            with self.subTest(tag=tag), self.assertRaises(SystemExit):
                doc = manifest()
                ET.SubElement(doc.find('application'), tag, name='other')
                check_components(doc)

    def test_aapt2_typed_values_and_nesting(self):
        doc = manifest_tree('''  E: manifest (line=2)
      E: application (line=10)
        A: http://schemas.android.com/apk/res/android:allowBackup(0x01010280)=false
          E: provider (line=11)
            A: http://schemas.android.com/apk/res/android:name(0x01010003)="test" (Raw: "test")
          E: activity-alias (line=22)
            A: http://schemas.android.com/apk/res/android:enabled(0x0101000e)=true''')
        self.assertEqual(doc.find('application').attrib, {'allowBackup': 'false'})
        self.assertEqual(doc.find('application/provider').attrib, {'name': 'test'})
        self.assertEqual(doc.find('application/activity-alias').attrib, {'enabled': 'true'})


if __name__ == '__main__':
    unittest.main()
