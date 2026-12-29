"""手机空间不够时，启封应该怎么做。

真的造一个 5 GB 的压缩包太慢，所以用 free 模拟「手机只剩多少空间」，压缩包只要几 MB。
启封规定：至少给手机留 300 MB，不会把空间全用光。
"""
import gzip
import zipfile

import pytest

MB = 1024 * 1024
KEEP = 300 * MB


# ---------- 第一关：解压前就知道放不下 ----------

@pytest.mark.parametrize("free, expected", [
    (KEEP + 2 * MB, "OK"),               # 解完刚好还剩 300 MB：可以
    (KEEP + 2 * MB - 1, "NO_SPACE"),     # 只差 1 个字节：不行
    (1 * MB, "NO_SPACE"),                # 差得很远
], ids=["just-fits", "one-byte-short", "far-too-small"])
def test_checks_space_before_starting(qifeng, tmp_path, free, expected):
    # 准备：解压后刚好 2 MB
    archive = tmp_path / "video.zip"
    with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("video.mp4", bytes(2 * MB))
    before = archive.read_bytes()
    out = tmp_path / "out"
    out.mkdir()

    # 操作
    result = qifeng.extract(archive, out, free=free)

    # 核对
    assert result.state == expected
    if expected == "OK":
        assert (out / "video" / "video.mp4").stat().st_size == 2 * MB
    else:
        assert list(out.iterdir()) == [], "什么都不该留下，空间和原来一样多"
    assert archive.read_bytes() == before


# ---------- 第二关：解到一半才发现放不下 ----------
# 单个文件压成的 .gz 不写明解压后多大，第一关拦不住，只能边解压边看。

def test_stops_halfway_and_gives_space_back(qifeng, tmp_path):
    # 准备：解压后 80 MB；手机除了要留的 300 MB，只多出 10 MB
    archive = tmp_path / "video.mp4.gz"
    archive.write_bytes(gzip.compress(bytes(80 * MB), compresslevel=1))
    before = archive.read_bytes()
    out = tmp_path / "out"
    out.mkdir()
    (out / "mine.txt").write_bytes(b"mine")

    # 操作
    result = qifeng.extract(archive, out, free=KEEP + 10 * MB)

    # 核对：停下来，说明是空间不够
    assert result.state == "NO_SPACE"
    # 解了一半的删掉，空间还回来；用户自己的文件和压缩包都不动
    assert [p.name for p in out.iterdir()] == ["mine.txt"]
    assert (out / "mine.txt").read_bytes() == b"mine"
    assert archive.read_bytes() == before
