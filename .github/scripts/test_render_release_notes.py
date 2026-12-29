#!/usr/bin/env python3
"""render_release_notes.py 的独立 unittest（全在临时目录运行，不污染真实工作区）。"""
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parent / "render_release_notes.py"
TAG = "v9.9.9"
VERSION = "9.9.9"
CERT = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66"
PREV = "v9.9.8"
REPO = "EchoPing07/kemaolife"


def run(cmd, cwd, env=None):
    return subprocess.run(cmd, cwd=cwd, env=env, capture_output=True, text=True, encoding="utf-8", errors="replace", check=True)


class RenderReleaseNotesTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def run_render(self, cwd, prev=PREV, range_=None):
        env = os.environ.copy()
        env.update({
            "TAG": TAG,
            "VERSION": VERSION,
            "ANDROID_CERT_SHA256": CERT,
            "PREV_TAG": prev,
            "GITHUB_REPOSITORY": REPO,
        })
        if range_ is not None:
            env["RANGE"] = range_
        else:
            env.pop("RANGE", None)
        run([sys.executable, str(SCRIPT)], cwd=cwd, env=env)
        return (cwd / "dist" / "RELEASE_NOTES.md").read_text(encoding="utf-8")

    def init_git_repo(self):
        run(["git", "init", "-q", "-b", "main"], self.root)
        run(["git", "config", "user.name", "Test User"], self.root)
        run(["git", "config", "user.email", "<user>@example.com"], self.root)
        run(["git", "commit", "-q", "--allow-empty", "-m", "chore: 基线提交"], self.root)
        run(["git", "tag", PREV], self.root)
        return self.root

    def test_override_notes_and_single_download_matrix(self):
        notes_dir = self.root / ".github" / "release-notes"
        notes_dir.mkdir(parents=True)
        override = (
            "> [!IMPORTANT]\n> 覆盖安装提示。\n\n"
            "### 通用更新\n\n- 通用能力更新\n\n"
            "### Android\n\n- Android 修复\n\n"
            "### iOS\n\n- iOS 修复\n\n"
            "### 桌面端\n\n- 桌面共用\n- **[仅 Windows]** 单平台\n\n"
            "### CLI 与工具\n\n- CLI 修复"
        )
        (notes_dir / f"{TAG}.md").write_text(override + "\n", encoding="utf-8")

        out = self.run_render(self.root)
        self.assertIn(f"## 更新内容\n\n{override}\n\n## 下载", out)
        dl_section = out.split("## 下载", 1)[1]
        self.assertNotIn("### Mobile", out)
        self.assertNotIn("### Desktop", out)
        self.assertNotIn("### CLI\n", out)
        self.assertNotIn("| 系统 | 架构 | 下载 |", out)
        self.assertEqual(1, dl_section.count("| 形态 | 平台 | 下载 | 说明 |"))

        lines = dl_section.splitlines()
        table_start = next(i for i, l in enumerate(lines) if l.startswith("| 形态 | 平台 | 下载 | 说明 |"))
        matrix_rows = [l for l in lines[table_start:] if l.startswith("|")]
        self.assertEqual(9, len(matrix_rows))  # 表头 + 分隔行 + 7 行数据
        self.assertEqual(7, sum(1 for l in matrix_rows if not l.startswith("|---") and not l.startswith("| 形态")))

        dl_base = f"https://github.com/{REPO}/releases/download/{TAG}"
        expected_assets = [
            f"kemaolife-mobile_{VERSION}_android_arm64-v8a.apk",
            f"kemaolife-mobile_{VERSION}_android_armeabi-v7a.apk",
            f"kemaolife-mobile_{VERSION}_android_x86_64.apk",
            f"kemaolife-mobile_{VERSION}_android_x86.apk",
            f"kemaolife-mobile_{VERSION}_ios.ipa",
            f"kemaolife-desktop_{VERSION}_windows_amd64.zip",
            f"kemaolife-desktop_{VERSION}_windows_arm64.zip",
            f"kemaolife-desktop_{VERSION}_darwin_arm64.zip",
            f"kemaolife-desktop_{VERSION}_darwin_amd64.zip",
            f"kemaolife-desktop_{VERSION}_linux_amd64.tar.gz",
            f"kemaolife-desktop_{VERSION}_linux_arm64.tar.gz",
            f"kemaolife-cli_{VERSION}_linux_amd64.tar.gz",
            f"kemaolife-cli_{VERSION}_linux_arm64.tar.gz",
            f"kemaolife-cli_{VERSION}_linux_armv7.tar.gz",
            f"kemaolife-cli_{VERSION}_darwin_arm64.tar.gz",
            f"kemaolife-cli_{VERSION}_darwin_amd64.tar.gz",
            f"kemaolife-skill_{VERSION}.zip",
        ]
        self.assertEqual(17, len(expected_assets))
        for asset in expected_assets:
            self.assertIn(f"]({dl_base}/{asset})", dl_section)

        self.assertIn(CERT, dl_section)
        for doc in ("android.md", "ios.md", "windows.md", "macos.md", "linux.md", "cli.md"):
            self.assertIn(f"https://github.com/{REPO}/blob/{TAG}/docs/{doc}", dl_section)
        self.assertIn(f"[SHA256SUMS]({dl_base}/SHA256SUMS)（以上全部包）", out)
        self.assertIn(f"**Full Changelog**: https://github.com/{REPO}/compare/{PREV}...{TAG}", out)
        self.assertFalse((Path(__file__).resolve().parent.parent.parent / "dist").exists())

    def test_auto_changelog_group_mapping_order_and_pr_links(self):
        self.init_git_repo()
        subjects = [
            "feat(android): 安卓课表优化 (#101)",
            "feat(ios): 苹果桌面小组件 (#102)",
            "feat(desktop): 三桌面托盘优化 (#103)",
            "feat(windows): 安装脚本调整 (#104)",
            "feat(macos): 菜单栏提示优化 (#105)",
            "feat(linux): 自启脚本修复 (#106)",
            "feat(cli): 新增导出参数 (#107)",
            "feat(skill): 更新 agent skill (#108)",
            "fix(core): 修复会话重登 (#109)",
            "优化无 scope 提交说明 (#24) (#25)",
        ]
        for subject in subjects:
            run(["git", "commit", "-q", "--allow-empty", "-m", subject], self.root)
        run(["git", "tag", TAG], self.root)

        out = self.run_render(self.root)
        changelog = out.split("## 更新内容\n\n", 1)[1].split("\n\n## 下载", 1)[0]
        headings = [l for l in changelog.splitlines() if l.startswith("### ")]
        self.assertEqual(
            ["### 通用更新", "### Android", "### iOS", "### 桌面端", "### CLI 与工具"],
            headings,
        )
        for old in ("### Mobile", "### Desktop", "### CLI\n", "### Other"):
            self.assertNotIn(old, changelog)

        pos = {h: changelog.index(h) for h in headings}
        self.assertIn("- 修复会话重登 ([#109](https://github.com/EchoPing07/kemaolife/pull/109))", changelog[pos["### 通用更新"]:])
        self.assertIn("- 优化无 scope 提交说明 ([#25](https://github.com/EchoPing07/kemaolife/pull/25))", changelog[pos["### 通用更新"]:])
        self.assertIn("- 安卓课表优化 ([#101](https://github.com/EchoPing07/kemaolife/pull/101))", changelog[pos["### Android"]:pos["### iOS"]])
        self.assertIn("- 苹果桌面小组件 ([#102](https://github.com/EchoPing07/kemaolife/pull/102))", changelog[pos["### iOS"]:pos["### 桌面端"]])
        desktop_block = changelog[pos["### 桌面端"]:pos["### CLI 与工具"]]
        for text in ("三桌面托盘优化", "安装脚本调整", "菜单栏提示优化", "自启脚本修复"):
            self.assertIn(text, desktop_block)
        cli_block = changelog[pos["### CLI 与工具"]:]
        self.assertIn("新增导出参数", cli_block)
        self.assertIn("更新 agent skill", cli_block)

        # 无 PREV_TAG 时不输出 Full Changelog。
        out_no_prev = self.run_render(self.root, prev="", range_=f"{PREV}..{TAG}")
        self.assertNotIn("**Full Changelog**", out_no_prev)


if __name__ == "__main__":
    unittest.main()
