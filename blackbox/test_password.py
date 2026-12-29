"""密码错误时，启封应该怎么做。

data/locked.zip 是用 Bandizip 加密的压缩包，里面只有 secret.txt，密码是 right123（只用于测试）。
"""
import shutil
from pathlib import Path

LOCKED = Path(__file__).parent / "data" / "locked.zip"


def test_wrong_password(qifeng, tmp_path):
    # 准备：一个加密的压缩包；要解压到的地方，本来就放着用户自己的一个文件
    archive = tmp_path / "locked.zip"
    shutil.copy(LOCKED, archive)
    before = archive.read_bytes()
    out = tmp_path / "out"
    out.mkdir()
    (out / "mine.txt").write_bytes(b"mine")

    # 操作：故意输错密码
    result = qifeng.extract(archive, out, "wrong")

    # 核对 1：提醒密码错误
    assert result.state == "WRONG_PASSWORD", result.why
    # 核对 2：启封新建的 locked 文件夹清理掉了，用户自己的文件还在
    assert [p.name for p in out.iterdir()] == ["mine.txt"]
    assert (out / "mine.txt").read_bytes() == b"mine"
    # 核对 3：原来的压缩包和之前一模一样
    assert archive.read_bytes() == before


def test_right_password(qifeng, tmp_path):
    """对照：同一个压缩包，密码对了就能解开。

    没有这条的话，启封就算不管输什么都说「密码错误」，上面那条也会通过。
    """
    out = tmp_path / "out"
    result = qifeng.extract(LOCKED, out, "right123")
    assert result.state == "OK", result.why
    assert (out / "locked" / "secret.txt").read_bytes() == b"top secret"
