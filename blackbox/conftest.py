"""pytest 的架子。pytest 会自动读这个文件，里面的工具所有测试都能用。

写测试时只要会用两样东西：
    qifeng.extract(压缩包, 解压到哪, 密码)   让启封解压，返回结果（加 free=字节数，可以模拟手机只剩多少空间）
    qifeng.copy(源文件夹, 目标文件夹)        让启封复制，返回结果
"""
import os
import shutil
import subprocess
from collections import namedtuple
from pathlib import Path

import pytest

PROJECT = Path(__file__).resolve().parent.parent
WINDOWS = os.name == "nt"

# state：启封给的结论，比如 "OK"、"WRONG_PASSWORD"、"FAILED"
# why：  出错时给用户看的提示，没出错就是空的
Result = namedtuple("Result", "state why")


def pytest_configure(config):
    # 临时文件放进项目的 build 文件夹（不会上传），不占 C 盘
    if not config.option.basetemp:
        (PROJECT / "build").mkdir(exist_ok=True)
        config.option.basetemp = str(PROJECT / "build" / "pytest-tmp")


def find_java():
    home = os.environ.get("JAVA_HOME")
    if home:
        return str(Path(home) / "bin" / "java")
    java = shutil.which("java")
    if not java:
        pytest.exit("没找到 Java：请先设置 JAVA_HOME", returncode=2)
    return java


class Qifeng:
    """在电脑上运行启封真正的解压、复制代码。"""

    def __init__(self, java, classpath):
        self.java = java
        self.env = {**os.environ, "CLASSPATH": classpath}

    def _run(self, *args, java_options=()):
        p = subprocess.run(
            [self.java, *java_options, "com.jieyahe.app.Cli", *map(str, args)],
            env=self.env, capture_output=True, encoding="utf-8", errors="replace", timeout=60,
        )
        # 这里失败说明架子自己坏了，不是启封解压失败
        assert p.returncode == 0, "启封的测试入口没跑起来：\n" + p.stderr
        return Result(p.stdout.strip(), p.stderr.strip())

    def extract(self, archive, out, password=None, free=None):
        """free：模拟手机只剩多少字节，不写就当作空间很大。"""
        return self._run("extract", archive, out, *([] if password is None else [password]),
                         java_options=[] if free is None else [f"-Dfree={free}"])

    def copy(self, src, dst):
        return self._run("copy", src, dst)


@pytest.fixture(scope="session")
def qifeng():
    """每次跑测试先编译一遍，保证测的是最新的代码。整轮只编译一次。"""
    gradlew = [str(PROJECT / "gradlew.bat")] if WINDOWS else ["bash", str(PROJECT / "gradlew")]
    p = subprocess.run([*gradlew, "testClasspath", "--quiet"], cwd=PROJECT, capture_output=True, text=True, errors="replace")
    if p.returncode != 0:
        pytest.exit("启封的代码没编译过：\n" + p.stdout + p.stderr, returncode=2)
    lines = (PROJECT / "app" / "build" / "test-classpath.txt").read_text(encoding="utf-8").splitlines()
    return Qifeng(find_java(), os.pathsep.join(lines))
