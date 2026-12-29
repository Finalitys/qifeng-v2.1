"""同一个压缩包解压了两次，启封应该怎么做。"""
import zipfile

PHOTOS = {"beach.jpg": b"beach", "blurry.jpg": b"blurry", "dark.jpg": b"too dark"}


def read_all(folder):
    return {p.relative_to(folder).as_posix(): p.read_bytes() for p in folder.rglob("*") if p.is_file()}


def test_second_time_goes_to_a_new_folder(qifeng, tmp_path):
    # 准备：上周解压过一次，之后用户自己动过里面的照片
    archive = tmp_path / "trip.zip"
    with zipfile.ZipFile(archive, "w") as z:
        for name, data in PHOTOS.items():
            z.writestr(name, data)
    out = tmp_path / "out"
    assert qifeng.extract(archive, out).state == "OK"
    old = out / "trip"
    (old / "blurry.jpg").unlink()                    # 删掉拍糊的
    (old / "dark.jpg").write_bytes(b"fixed")         # 修好太暗的，存在原来的位置
    mine = read_all(old)

    # 操作：忘了解压过，又解压一次
    result = qifeng.extract(archive, out)

    # 核对 1：新的放进「trip (2)」，里面和压缩包一样
    assert result.state == "OK", result.why
    assert sorted(p.name for p in out.iterdir()) == ["trip", "trip (2)"]
    assert read_all(out / "trip (2)") == PHOTOS
    # 核对 2：上周的文件夹一点没变——修好的照片还在，删掉的没有又冒出来
    assert read_all(old) == mine

    # 再来第三次：应该是「trip (3)」，前两个都不动
    assert qifeng.extract(archive, out).state == "OK"
    assert sorted(p.name for p in out.iterdir()) == ["trip", "trip (2)", "trip (3)"]
    assert read_all(old) == mine
    assert read_all(out / "trip (2)") == PHOTOS
