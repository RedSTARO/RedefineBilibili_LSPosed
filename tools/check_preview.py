#!/usr/bin/env python3
"""Smoke-test the installed debug preview on one selected, unlocked test phone.

Only the preview's own controls are eligible for taps. Starts and restarts that
package, changes its UI settings and ends with its default settings. No host app,
system settings, disk dumps, screenshots or unfiltered device logs are used.
"""
import argparse
import re
import subprocess
import xml.etree.ElementTree as ET


PACKAGE = 'com.redstar.redefinebili.debug'
ACTIVITY = PACKAGE + '/com.redstar.redefinebili.demo.DemoActivity'


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


class Preview:
    def __init__(self, serial):
        self.target = ['adb', '-s', serial]
        self.nodes = []

    def adb(self, *args):
        return subprocess.check_output(self.target + list(args), timeout=25)

    def start(self):
        self.adb('shell', 'am', 'start', '-S', '-W', '-n', ACTIVITY)
        self.refresh()

    def refresh(self):
        raw = self.adb('exec-out', 'uiautomator', 'dump', '/dev/tty')
        check(b'<hierarchy' in raw and b'</hierarchy>' in raw, 'No accessibility tree')
        tree = ET.fromstring(raw[raw.index(b'<hierarchy'):raw.index(b'</hierarchy>') + 12])
        self.nodes = [n.attrib for n in tree.iter('node') if n.get('package') == PACKAGE]
        check(self.nodes, 'Preview is not the active window; stopping')

    def find(self, prefix):
        for n in self.nodes:
            if n['content-desc'].startswith(prefix) or n['text'].startswith(prefix):
                return n
        return None

    def tap(self, prefix):
        n = self.find(prefix)
        # Android's single-choice AlertDialog dispatches row taps via its parent ListView.
        check(n and n['enabled'] == 'true' and (n['clickable'] == 'true' or
              n['class'] == 'android.widget.CheckedTextView'), 'Unavailable: ' + prefix)
        x, y, right, bottom = map(int, re.findall(r'\d+', n['bounds']))
        self.adb('shell', 'input', 'tap', str((x + right) // 2), str((y + bottom) // 2))
        self.refresh()

    def back(self):
        check(self.nodes, 'No preview window')
        self.adb('shell', 'input', 'keyevent', 'KEYCODE_BACK')
        self.refresh()

    def dock(self, tabs, post, selected, floating=True):
        rows = [n for n in self.nodes if '，第 ' in n['content-desc'] and n['clickable'] == 'true']
        check(len(rows) == tabs - int(post), 'Unexpected number of tabs')
        check(bool(self.find('发布')) == post, 'Unexpected action visibility')
        active = [n for n in rows if n['selected'] == 'true']
        check(len(active) == 1 and active[0]['content-desc'].startswith(selected), 'Wrong selection')
        left = min(int(re.findall(r'\d+', n['bounds'])[0]) for n in rows)
        check((left > 0) == floating, 'Unexpected dock margin')
        print(f'{tabs} items; publish={post}; selected={selected}; left={left}px', flush=True)

    def run(self):
        self.start()
        self.tap('模块设置')
        self.tap('恢复默认')
        self.dock(5, True, '首页')
        self.tap('动态，第')
        self.dock(5, True, '动态')
        check('99' not in self.find('动态，第')['content-desc'], 'Badge did not clear')
        self.tap('发布')
        self.tap('取消')
        self.dock(5, True, '动态')
        self.tap('首页，第')
        self.tap('首页，第')
        for count in range(3, 7):
            for post in (False, True):
                self.tap('导航布局')
                self.tap(f'{count} 项 · ' + ('含发布' if post else '无发布'))
                self.dock(count, post, '首页')
        self.tap('模块设置')
        self.tap('启用悬浮底栏')
        check(self.find('紧凑样式')['enabled'] == 'false', 'Dependent setting stayed enabled')
        self.tap('应用')
        self.dock(6, True, '首页', floating=False)
        self.start()
        self.dock(5, True, '首页', floating=False)
        self.tap('播放预览，')
        check(self.find('进入全屏') and not self.find('首页，第'), 'Player route failed')
        self.tap('模块设置')
        check(self.find('播放器状态栏沉浸')['checked'] == 'true', 'Dock and player switches coupled')
        self.tap('播放器状态栏沉浸')
        self.tap('应用')
        self.tap('进入全屏')
        check(self.find('退出全屏') and not self.find('本地预览'), 'Fullscreen failed')
        self.back()
        check(self.find('进入全屏') and self.find('本地预览'), 'Back did not restore inline mode')
        self.back()
        self.dock(5, True, '首页', floating=False)
        self.tap('模块设置')
        check(self.find('播放器状态栏沉浸')['checked'] == 'false', 'Player switch did not persist')
        self.tap('启用悬浮底栏')
        self.tap('减少动态效果')
        self.tap('水平边距 24 dp')
        self.tap('应用')
        self.dock(5, True, '首页')
        self.tap('模块设置')
        self.tap('恢复默认')
        self.dock(5, True, '首页')
        self.tap('播放预览，')
        self.tap('进入全屏')
        self.tap('退出全屏')
        self.tap('返回')
        self.dock(5, True, '首页')
        print('PASS: preview layouts, selection, action cancellation, settings, restart and fullscreen')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('-s', '--serial', required=True, help='ADB serial of the dedicated preview phone')
    Preview(parser.parse_args().serial).run()
