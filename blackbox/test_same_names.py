"""压缩包里的几个文件，解压到手机上名字会变成一样的：一个都不能少。"""
import datetime
import zipfile


def test_every_song_is_kept(qifeng, tmp_path):
    # 准备：手机不允许名字里有 ? 和 *，启封会换成 _，于是三首歌的名字就撞了
    archive = tmp_path / "songs.zip"
    with zipfile.ZipFile(archive, "w") as z:
        z.writestr("why?.mp3", b"song 1")
        z.writestr("why*.mp3", b"song 2")
        z.writestr("why_.mp3", b"song 3")
    out = tmp_path / "out"

    # 操作
    result = qifeng.extract(archive, out)

    # 核对：三首都在，后面两首自动加上编号
    assert result.state == "OK", result.why
    songs = {p.name: p.read_bytes() for p in (out / "songs").iterdir()}
    assert songs == {"why_.mp3": b"song 1", "why_ (2).mp3": b"song 2", "why_ (3).mp3": b"song 3"}


def test_photo_keeps_its_date(qifeng, tmp_path):
    # 准备：2017 年的照片
    archive = tmp_path / "old.zip"
    with zipfile.ZipFile(archive, "w") as z:
        z.writestr(zipfile.ZipInfo("photo.jpg", (2017, 7, 14, 10, 40, 0)), b"photo")
    out = tmp_path / "out"

    # 操作
    result = qifeng.extract(archive, out)

    # 核对：解压后还是 2017 年的，不会变成今天
    assert result.state == "OK", result.why
    date = datetime.datetime.fromtimestamp((out / "old" / "photo.jpg").stat().st_mtime)
    assert date == datetime.datetime(2017, 7, 14, 10, 40, 0)
