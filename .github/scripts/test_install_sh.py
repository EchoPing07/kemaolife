#!/usr/bin/env python3
"""本地 mock HTTP 端到端测试根目录 install.sh（含交互菜单与非交互模式），不访问外部网络。"""
import hashlib
import http.server
import io
import os
import shutil
import socketserver
import subprocess
import tarfile
import tempfile
import threading
import unittest

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
INSTALL_SH = os.path.join(REPO_ROOT, "install.sh")
LATEST_TAG = "v0.7.3"
LATEST_VER = "0.7.3"
PINNED_TAG = "v0.7.2"
PINNED_VER = "0.7.2"


def find_sh():
    sh = shutil.which("sh")
    if not sh:
        raise RuntimeError("未找到 POSIX sh 可执行文件")
    return sh


def make_archive(binary_body: bytes) -> bytes:
    buf = io.BytesIO()
    with tarfile.open(fileobj=buf, mode="w:gz") as tf:
        for name, data, mode in (
            ("kemaolife", binary_body, 0o755),
            ("LICENSE", b"MIT\n", 0o644),
            ("INSTALL.txt", b"install\n", 0o644),
        ):
            info = tarfile.TarInfo(name=name)
            info.size = len(data)
            info.mode = mode
            tf.addfile(info, io.BytesIO(data))
    return buf.getvalue()


def sha256_hex(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


class MockReleaseServer:
    """模拟 GitHub Releases 的重定向、资产下载、镜像前缀与瞬断重试。"""

    def __init__(self):
        self.assets = {}
        self.requests = []
        self.bad_checksum_asset = None
        self.fail_once_paths = set()

        latest_linux = make_archive(b"#!/bin/sh\necho 'kemaolife 0.7.3 (mock)'\n")
        latest_darwin = make_archive(b"#!/bin/sh\necho 'kemaolife 0.7.3 darwin (mock)'\n")
        pinned_linux = make_archive(b"#!/bin/sh\necho 'kemaolife 0.7.2 (mock)'\n")

        self._register_release(LATEST_TAG, {
            f"kemaolife-cli_{LATEST_VER}_linux_amd64.tar.gz": latest_linux,
            f"kemaolife-cli_{LATEST_VER}_darwin_arm64.tar.gz": latest_darwin,
        })
        # 旧版本（<= v0.8.0）使用不带 -cli 前缀的历史包名，测试回落兼容性。
        self._register_release(PINNED_TAG, {
            f"kemaolife_{PINNED_VER}_linux_amd64.tar.gz": pinned_linux,
        })

        server_self = self

        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, fmt, *args):
                pass

            def do_GET(self):
                server_self.requests.append(self.path)
                path = self.path
                mirror_prefix = "/https://github.com/EchoPing07/kemaolife"
                is_mirror = False
                if path.startswith(mirror_prefix):
                    is_mirror = True
                    path = path[len(mirror_prefix):]

                if path in server_self.fail_once_paths:
                    server_self.fail_once_paths.remove(path)
                    self.send_response(503)
                    self.end_headers()
                    return

                if path == "/releases/latest":
                    target = f"/releases/tag/{LATEST_TAG}"
                    if is_mirror:
                        target = mirror_prefix + target
                    self.send_response(302)
                    self.send_header("Location", target)
                    self.end_headers()
                    return

                if path == f"/releases/tag/{LATEST_TAG}":
                    self.send_response(200)
                    self.end_headers()
                    self.wfile.write(b"ok")
                    return

                if path in server_self.assets:
                    data = server_self.assets[path]
                    if server_self.bad_checksum_asset == path:
                        data = data + b"tampered"
                    self.send_response(200)
                    self.send_header("Content-Length", str(len(data)))
                    self.end_headers()
                    self.wfile.write(data)
                    return

                self.send_response(404)
                self.end_headers()

        self.httpd = socketserver.TCPServer(("127.0.0.1", 0), Handler)
        self.port = self.httpd.server_address[1]
        self.base_url = f"http://127.0.0.1:{self.port}"
        self.thread = threading.Thread(target=self.httpd.serve_forever, daemon=True)

    def _register_release(self, tag, files):
        sums_lines = []
        for name, data in files.items():
            self.assets[f"/releases/download/{tag}/{name}"] = data
            sums_lines.append(f"{sha256_hex(data)}  {name}\n")
        self.assets[f"/releases/download/{tag}/SHA256SUMS"] = "".join(sums_lines).encode("utf-8")

    def __enter__(self):
        self.thread.start()
        return self

    def __exit__(self, exc_type, exc, tb):
        self.httpd.shutdown()
        self.httpd.server_close()


class TestInstallScript(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.sh = find_sh()
        cls.server = MockReleaseServer()
        cls.server.__enter__()

    @classmethod
    def tearDownClass(cls):
        cls.server.__exit__(None, None, None)

    def setUp(self):
        self.server.requests.clear()
        self.server.bad_checksum_asset = None
        self.server.fail_once_paths.clear()

    def run_install(self, args=None, extra_env=None, stdin_text=None, interactive=False):
        env = os.environ.copy()
        for k in (
            "KEMAOLIFE_VERSION",
            "KEMAOLIFE_INSTALL_DIR",
            "KEMAOLIFE_MIRROR",
            "KEMAOLIFE_BASE_URL",
            "KEMAOLIFE_OS",
            "KEMAOLIFE_ARCH",
            "KEMAOLIFE_INTERACTIVE",
            "KEMAOLIFE_IGNORE_PATH_EXISTING",
            "KEMAOLIFE_RETRIES",
        ):
            env.pop(k, None)
        env["KEMAOLIFE_INTERACTIVE"] = "1" if interactive else "0"
        env["KEMAOLIFE_IGNORE_PATH_EXISTING"] = "1"
        env["KEMAOLIFE_RETRIES"] = "2"
        if extra_env:
            env.update(extra_env)
        cmd = [self.sh, INSTALL_SH] + (args or [])
        return subprocess.run(
            cmd,
            input=stdin_text,
            env=env,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=30,
        )

    def test_lf_and_no_bom(self):
        with open(INSTALL_SH, "rb") as f:
            raw = f.read()
        self.assertFalse(raw.startswith(b"\xef\xbb\xbf"), "install.sh 不应带 UTF-8 BOM")
        self.assertNotIn(b"\r", raw, "install.sh 必须是纯 LF 行尾")

    def test_syntax_check(self):
        res = subprocess.run([self.sh, "-n", INSTALL_SH], capture_output=True, text=True)
        self.assertEqual(res.returncode, 0, res.stderr)

    def test_help(self):
        res = self.run_install(["--help"])
        self.assertEqual(res.returncode, 0, res.stderr)
        self.assertIn("KEMAOLIFE_MIRROR", res.stdout)
        self.assertIn("--update", res.stdout)
        self.assertIn("--uninstall", res.stdout)

    def test_install_latest_update_and_uninstall(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            res = self.run_install(
                ["--yes", "--dir", dest],
                extra_env={
                    "KEMAOLIFE_BASE_URL": self.server.base_url,
                    "KEMAOLIFE_OS": "linux",
                    "KEMAOLIFE_ARCH": "amd64",
                },
            )
            self.assertEqual(res.returncode, 0, f"stdout={res.stdout}\nstderr={res.stderr}")
            binary = os.path.join(dest, "kemaolife")
            self.assertTrue(os.path.isfile(binary))
            with open(binary, "rb") as f:
                self.assertIn(b"0.7.3", f.read())
            self.assertIn("/releases/latest", self.server.requests)
            self.assertIn("尚未加入当前 PATH", res.stdout)

            # --update 检测到已是最新版时跳过下载
            self.server.requests.clear()
            up = self.run_install(
                ["--update", "--dir", dest],
                extra_env={
                    "KEMAOLIFE_BASE_URL": self.server.base_url,
                    "KEMAOLIFE_OS": "linux",
                    "KEMAOLIFE_ARCH": "amd64",
                },
            )
            self.assertEqual(up.returncode, 0, up.stderr)
            self.assertIn("无需更新", up.stdout)
            self.assertFalse(
                any(r.endswith(".tar.gz") for r in self.server.requests),
                self.server.requests,
            )

            # 卸载并保留配置
            un = self.run_install(["--uninstall", "--dir", dest])
            self.assertEqual(un.returncode, 0, un.stderr)
            self.assertFalse(os.path.exists(binary))
            self.assertIn("配置与缓存已保留", un.stdout)

    def test_install_pinned_version_and_upgrade(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            res1 = self.run_install(
                ["--version", "0.7.2", "--dir", dest],
                extra_env={
                    "KEMAOLIFE_BASE_URL": self.server.base_url,
                    "KEMAOLIFE_OS": "linux",
                    "KEMAOLIFE_ARCH": "amd64",
                },
            )
            self.assertEqual(res1.returncode, 0, res1.stderr)
            self.assertNotIn("/releases/latest", self.server.requests)
            binary = os.path.join(dest, "kemaolife")
            with open(binary, "rb") as f:
                self.assertIn(b"0.7.2", f.read())

            # --update 从 0.7.2 升级到 0.7.3
            res2 = self.run_install(
                ["--update", "--dir", dest],
                extra_env={
                    "KEMAOLIFE_BASE_URL": self.server.base_url,
                    "KEMAOLIFE_OS": "linux",
                    "KEMAOLIFE_ARCH": "amd64",
                },
            )
            self.assertEqual(res2.returncode, 0, res2.stderr)
            self.assertIn("v0.7.2 -> v0.7.3", res2.stdout)
            with open(binary, "rb") as f:
                self.assertIn(b"0.7.3", f.read())

    def test_interactive_menu_install_skip_switch_and_uninstall_purge(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            cfg_home = os.path.join(tmp, "cfg")
            cache_home = os.path.join(tmp, "cache")
            os.makedirs(os.path.join(cfg_home, "kemaolife"))
            os.makedirs(os.path.join(cache_home, "kemaolife"))
            base_env = {
                "KEMAOLIFE_BASE_URL": self.server.base_url,
                "KEMAOLIFE_OS": "linux",
                "KEMAOLIFE_ARCH": "amd64",
                "XDG_CONFIG_HOME": cfg_home,
                "XDG_CACHE_HOME": cache_home,
            }

            # 1) 菜单选 1：回车沿用默认目录、回车直连 GitHub
            res_install = self.run_install(
                ["--dir", dest],
                extra_env=base_env,
                stdin_text="1\n\n\n",
                interactive=True,
            )
            self.assertEqual(res_install.returncode, 0, f"stdout={res_install.stdout}\nstderr={res_install.stderr}")
            self.assertIn("科贸生活 · kemaolife CLI 管理脚本", res_install.stdout)
            self.assertIn("当前状态：未安装", res_install.stdout)
            binary = os.path.join(dest, "kemaolife")
            self.assertTrue(os.path.isfile(binary))

            # 2) 已是最新版时再次选 1，回车跳过重装
            self.server.requests.clear()
            res_skip = self.run_install(
                ["--dir", dest],
                extra_env=base_env,
                stdin_text="1\n\n\n\n",
                interactive=True,
            )
            self.assertEqual(res_skip.returncode, 0, res_skip.stderr)
            self.assertIn("已安装 v0.7.3", res_skip.stdout)
            self.assertIn("已跳过重装", res_skip.stdout)
            self.assertFalse(any(r.endswith(".tar.gz") for r in self.server.requests))

            # 3) 菜单选 2：切换指定版本 0.7.2
            res_switch = self.run_install(
                ["--dir", dest],
                extra_env=base_env,
                stdin_text="2\n0.7.2\n\n\n",
                interactive=True,
            )
            self.assertEqual(res_switch.returncode, 0, res_switch.stderr)
            with open(binary, "rb") as f:
                self.assertIn(b"0.7.2", f.read())

            # 4) 菜单选 3：确认卸载并清理配置与缓存
            res_un = self.run_install(
                ["--dir", dest],
                extra_env=base_env,
                stdin_text="3\ny\ny\n",
                interactive=True,
            )
            self.assertEqual(res_un.returncode, 0, res_un.stderr)
            self.assertFalse(os.path.exists(binary))
            self.assertFalse(os.path.exists(os.path.join(cfg_home, "kemaolife")))
            self.assertFalse(os.path.exists(os.path.join(cache_home, "kemaolife")))

            # 5) 菜单选 0：直接退出
            res_exit = self.run_install(
                ["--dir", dest],
                extra_env=base_env,
                stdin_text="0\n",
                interactive=True,
            )
            self.assertEqual(res_exit.returncode, 0, res_exit.stderr)
            self.assertIn("已退出", res_exit.stdout)

    def test_retry_recovers_from_transient_error(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            self.server.fail_once_paths.add(f"/releases/download/{LATEST_TAG}/SHA256SUMS")
            res = self.run_install(
                ["--yes", "--dir", dest],
                extra_env={
                    "KEMAOLIFE_BASE_URL": self.server.base_url,
                    "KEMAOLIFE_OS": "linux",
                    "KEMAOLIFE_ARCH": "amd64",
                },
            )
            self.assertEqual(res.returncode, 0, f"stdout={res.stdout}\nstderr={res.stderr}")
            self.assertIn("正在重试", res.stderr)
            self.assertTrue(os.path.isfile(os.path.join(dest, "kemaolife")))

    def test_mirror_prefix(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            res = self.run_install(
                ["--yes", "--dir", dest, "--mirror", self.server.base_url + "/"],
                extra_env={
                    "KEMAOLIFE_OS": "linux",
                    "KEMAOLIFE_ARCH": "amd64",
                },
            )
            self.assertEqual(res.returncode, 0, f"stdout={res.stdout}\nstderr={res.stderr}")
            self.assertTrue(
                any(r.startswith("/https://github.com/EchoPing07/kemaolife/releases/download/")
                    for r in self.server.requests),
                self.server.requests,
            )

    def test_darwin_arm64_and_experimental_warning(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            res = self.run_install(
                ["--yes", "--dir", dest],
                extra_env={
                    "KEMAOLIFE_BASE_URL": self.server.base_url,
                    "KEMAOLIFE_OS": "darwin",
                    "KEMAOLIFE_ARCH": "arm64",
                },
            )
            self.assertEqual(res.returncode, 0, res.stderr)
            self.assertIn("试验性支持", res.stderr)
            with open(os.path.join(dest, "kemaolife"), "rb") as f:
                self.assertIn(b"darwin", f.read())

    def test_checksum_mismatch_aborts(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            self.server.bad_checksum_asset = (
                f"/releases/download/{LATEST_TAG}/kemaolife-cli_{LATEST_VER}_linux_amd64.tar.gz"
            )
            res = self.run_install(
                ["--yes", "--dir", dest],
                extra_env={
                    "KEMAOLIFE_BASE_URL": self.server.base_url,
                    "KEMAOLIFE_OS": "linux",
                    "KEMAOLIFE_ARCH": "amd64",
                },
            )
            self.assertNotEqual(res.returncode, 0)
            self.assertIn("SHA256 校验失败", res.stderr)
            self.assertFalse(os.path.exists(os.path.join(dest, "kemaolife")))

    def test_invalid_version_rejected(self):
        res = self.run_install(
            ["--version", "../evil"],
            extra_env={
                "KEMAOLIFE_BASE_URL": self.server.base_url,
                "KEMAOLIFE_OS": "linux",
                "KEMAOLIFE_ARCH": "amd64",
            },
        )
        self.assertNotEqual(res.returncode, 0)
        self.assertIn("版本号格式无效", res.stderr)
        self.assertEqual(self.server.requests, [])

    def test_windows_os_rejected(self):
        res = self.run_install(
            ["--yes"],
            extra_env={
                "KEMAOLIFE_BASE_URL": self.server.base_url,
                "KEMAOLIFE_OS": "MINGW64_NT-10.0",
            },
        )
        self.assertNotEqual(res.returncode, 0)
        self.assertIn("Windows 暂不提供 CLI", res.stderr)

    def test_piped_stdin_with_env_vars(self):
        """模拟 curl -fsSL .../install.sh | KEMAOLIFE_VERSION=... sh 的非交互管道执行。"""
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            env = os.environ.copy()
            env.update({
                "KEMAOLIFE_BASE_URL": self.server.base_url,
                "KEMAOLIFE_VERSION": PINNED_TAG,
                "KEMAOLIFE_INSTALL_DIR": dest,
                "KEMAOLIFE_OS": "linux",
                "KEMAOLIFE_ARCH": "amd64",
                "KEMAOLIFE_INTERACTIVE": "0",
                "KEMAOLIFE_IGNORE_PATH_EXISTING": "1",
            })
            with open(INSTALL_SH, "r", encoding="utf-8") as f:
                script_text = f.read()
            res = subprocess.run(
                [self.sh, "-s"],
                input=script_text,
                env=env,
                capture_output=True,
                text=True,
                encoding="utf-8",
                errors="replace",
                timeout=30,
            )
            self.assertEqual(res.returncode, 0, f"stdout={res.stdout}\nstderr={res.stderr}")
            with open(os.path.join(dest, "kemaolife"), "rb") as f:
                self.assertIn(b"0.7.2", f.read())


if __name__ == "__main__":
    unittest.main(verbosity=2)
