"""压缩包只下载了一半（断网了），启封应该怎么做。"""
import gzip
import io
import random
import tarfile
import zipfile

import pytest

# 两个文件，内容是随机的（固定种子，每次都一样）。
# 不能太小：启封每次读 64 KB，半截要比这大，才能测到「解到一半才发现坏了」
FILES = {"a.bin": random.Random(1).randbytes(300_000), "b.bin": random.Random(2).randbytes(300_000)}


def make_zip():
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        for name, data in FILES.items():
            z.writestr(name, data)
    return buf.getvalue()


def make_tar(mode="w"):
    """返回（整个压缩包，第一个文件结束的位置）。"""
    buf = io.BytesIO()
    ends = []
    with tarfile.open(fileobj=buf, mode=mode) as t:
        for name, data in FILES.items():
            info = tarfile.TarInfo(name)
            info.size = len(data)
            t.addfile(info, io.BytesIO(data))
            ends.append(t.offset)
    return buf.getvalue(), ends[0]


def read_all(folder):
    return {p.relative_to(folder).as_posix(): p.read_bytes() for p in folder.rglob("*") if p.is_file()}


# 最后一种 notes.txt.gz 是单个文件压成的。启封会先建文件夹再解压它，解到一半才发现坏了，
# 所以只有它能测到「把解了一半的文件夹清理掉」；前面几种在建文件夹之前就发现不对了。
@pytest.mark.parametrize("name, whole, folder, files", [
    ("photos.zip", make_zip(), "photos", FILES),
    ("photos.tar", make_tar()[0], "photos", FILES),
    ("photos.tar.gz", make_tar("w:gz")[0], "photos", FILES),
    ("photos.tar.bz2", make_tar("w:bz2")[0], "photos", FILES),
    ("photos.tar.xz", make_tar("w:xz")[0], "photos", FILES),
    ("notes.txt.gz", gzip.compress(FILES["a.bin"]), "notes.txt", {"notes.txt": FILES["a.bin"]}),
], ids=["zip", "tar", "tar.gz", "tar.bz2", "tar.xz", "single-gz"])
def test_half_then_download_again(qifeng, tmp_path, name, whole, folder, files):
    # 准备：只有前半截的压缩包
    archive = tmp_path / name
    half = whole[:len(whole) // 2]
    archive.write_bytes(half)
    out = tmp_path / "out"
    out.mkdir()

    # 操作 1：直接解压半截的
    result = qifeng.extract(archive, out)

    # 核对：提示损坏、请重新下载；不留下解了一半的东西；压缩包没被动过
    assert result.state == "FAILED"
    assert "损坏" in result.why
    assert "重新下载" in result.why
    assert list(out.iterdir()) == []
    assert archive.read_bytes() == half

    # 操作 2：重新下载完整的，再解压一次
    archive.write_bytes(whole)
    result = qifeng.extract(archive, out)

    # 核对：解压成功；文件夹名字正确（不是「photos (2)」之类）；内容一模一样
    assert result.state == "OK", result.why
    assert [p.name for p in out.iterdir()] == [folder]
    assert read_all(out / folder) == files


# 这条测试抓到过一个真 bug（v3.1）：tar 刚好断在两个文件之间时，少了文件却说「解压成功」。
# 修好后留着它，以后谁不小心改坏了，马上就能发现。这叫「回归测试」。
# extra 是断口后面又多下载到的几个字节：下一个文件的信息占 512 字节，不满 512 就还看不出后面有文件。
@pytest.mark.parametrize("extra", [0, 1, 511, 512])
def test_tar_cut_between_two_files(qifeng, tmp_path, extra):
    whole, first_end = make_tar()
    archive = tmp_path / "photos.tar"
    archive.write_bytes(whole[:first_end + extra])      # 只有 a.bin，b.bin 没下载到
    out = tmp_path / "out"
    out.mkdir()

    result = qifeng.extract(archive, out)

    assert result.state == "FAILED"
    assert "重新下载" in result.why
    assert list(out.iterdir()) == []
