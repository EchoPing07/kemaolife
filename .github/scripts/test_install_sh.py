#!/usr/bin/env python3
"""本地 mock HTTP 端到端测试根目录 install.sh，不访问外部网络。"""
import hashlib
import http.server
import io
import os
import shutil
import socketserver
import subprocess
import sys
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
    """模拟 GitHub Releases 的重定向与资产下载，同时支持镜像前缀路径。"""

    def __init__(self):
        self.assets = {}
        self.requests = []
        self.bad_checksum_asset = None

        latest_linux = make_archive(b"#!/bin/sh\necho 'kemaolife 0.7.3 (mock)'\n")
        latest_darwin = make_archive(b"#!/bin/sh\necho 'kemaolife 0.7.3 darwin (mock)'\n")
        pinned_linux = make_archive(b"#!/bin/sh\necho 'kemaolife 0.7.2 (mock)'\n")

        self._register_release(LATEST_TAG, {
            f"kemaolife_{LATEST_VER}_linux_amd64.tar.gz": latest_linux,
            f"kemaolife_{LATEST_VER}_darwin_arm64.tar.gz": latest_darwin,
        })
        self._register_release(PINNED_TAG, {
            f"kemaolife_{PINNED_VER}_linux_amd64.tar.gz": pinned_linux,
        })

        server_self = self

        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, fmt, *args):
                pass

            def do_GET(self):
                server_self.requests.append(self.path)
                # 兼容 KEMAOLIFE_MIRROR 前缀形式：/https://github.com/EchoPing07/kemaolife/...
                path = self.path
                mirror_prefix = "/https://github.com/EchoPing07/kemaolife"
                is_mirror = False
                if path.startswith(mirror_prefix):
                    is_mirror = True
                    path = path[len(mirror_prefix):]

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

    def run_install(self, args=None, extra_env=None):
        env = os.environ.copy()
        for k in (
            "KEMAOLIFE_VERSION",
            "KEMAOLIFE_INSTALL_DIR",
            "KEMAOLIFE_MIRROR",
            "KEMAOLIFE_BASE_URL",
            "KEMAOLIFE_OS",
            "KEMAOLIFE_ARCH",
        ):
            env.pop(k, None)
        if extra_env:
            env.update(extra_env)
        cmd = [self.sh, INSTALL_SH] + (args or [])
        return subprocess.run(
            cmd,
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
        self.assertIn("--uninstall", res.stdout)

    def test_install_latest_and_uninstall(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            res = self.run_install(
                ["--dir", dest],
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

            # 卸载
            un = self.run_install(["--uninstall", "--dir", dest])
            self.assertEqual(un.returncode, 0, un.stderr)
            self.assertFalse(os.path.exists(binary))
            self.assertIn("配置与缓存已保留", un.stdout)

    def test_install_pinned_version_and_upgrade(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            # 不带 v 前缀也应规范化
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

            # 覆盖升级到 v0.7.3
            res2 = self.run_install(
                ["--version", "v0.7.3", "--dir", dest],
                extra_env={
                    "KEMAOLIFE_BASE_URL": self.server.base_url,
                    "KEMAOLIFE_OS": "linux",
                    "KEMAOLIFE_ARCH": "amd64",
                },
            )
            self.assertEqual(res2.returncode, 0, res2.stderr)
            with open(binary, "rb") as f:
                self.assertIn(b"0.7.3", f.read())

    def test_mirror_prefix(self):
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            res = self.run_install(
                ["--dir", dest, "--mirror", self.server.base_url + "/"],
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
                ["--dir", dest],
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
                f"/releases/download/{LATEST_TAG}/kemaolife_{LATEST_VER}_linux_amd64.tar.gz"
            )
            res = self.run_install(
                ["--dir", dest],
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
            [],
            extra_env={
                "KEMAOLIFE_BASE_URL": self.server.base_url,
                "KEMAOLIFE_OS": "MINGW64_NT-10.0",
            },
        )
        self.assertNotEqual(res.returncode, 0)
        self.assertIn("Windows 暂不提供 CLI", res.stderr)

    def test_piped_stdin_with_env_vars(self):
        """模拟 curl -fsSL .../install.sh | KEMAOLIFE_VERSION=... sh 的管道执行方式。"""
        with tempfile.TemporaryDirectory() as tmp:
            dest = os.path.join(tmp, "bin")
            env = os.environ.copy()
            env.update({
                "KEMAOLIFE_BASE_URL": self.server.base_url,
                "KEMAOLIFE_VERSION": PINNED_TAG,
                "KEMAOLIFE_INSTALL_DIR": dest,
                "KEMAOLIFE_OS": "linux",
                "KEMAOLIFE_ARCH": "amd64",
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
