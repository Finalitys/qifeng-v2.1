"""三条示范。每条都分三步：准备 → 操作 → 核对，和手写测试用例的「前置条件 → 步骤 → 预期结果」一一对应。

函数名以 test_ 开头，pytest 就会自动找到并运行。
括号里的 qifeng 和 tmp_path 由 pytest 自动送进来：
    qifeng    启封（见 conftest.py）
    tmp_path  这条测试专用的空文件夹，每条都是新的，互不影响
assert 的意思是「这里必须成立」，不成立这条测试就算失败。
"""
import zipfile

import pytest


def read_all(folder):
    """把文件夹里所有文件读出来：{相对路径: 内容}。"""
    return {p.relative_to(folder).as_posix(): p.read_bytes() for p in folder.rglob("*") if p.is_file()}


# ---------- 示范 1：正常情况 ----------
# 想验证：解出来的东西和压进去的一模一样，不多、不少、不变。
# 为什么这样测：只看「有没有报错」不够，文件可能少了一个，或者内容坏了。
#   压缩包由 Python 来造、结果由 Python 来核对，启封没法「自己给自己判对」。
# 数据怎么选：挑容易出问题的——中文名、空文件（0 字节）、多层文件夹。

def test_extracted_files_are_identical(qifeng, tmp_path):
    # 准备
    files = {
        "说明.txt": "你好，启封".encode("utf-8"),
        "空文件.txt": b"",
        "照片/2026/海边.jpg": bytes(range(256)) * 1000,
    }
    archive = tmp_path / "normal.zip"
    with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in files.items():
            z.writestr(name, data)
    out = tmp_path / "out"

    # 操作
    result = qifeng.extract(archive, out)

    # 核对：启封会按压缩包的名字新建一个文件夹 normal
    assert result.state == "OK", result.why
    assert read_all(out / "normal") == files


# ---------- 示范 2：恶意输入 ----------
# 想验证：压缩包里的文件名写成 ../../evil.txt（.. 是「上一层文件夹」），也不能写到解压文件夹外面。
# 为什么这样测：这是真实存在的攻击，叫 Zip Slip，坏人能借它覆盖你别处的文件。
# 怎样算对：不能只看「启封说 OK」，要去外面检查有没有多出文件。

def test_archive_cannot_write_outside_its_folder(qifeng, tmp_path):
    # 准备：out 放得深一些，这样就算真的跑出去了，也还在 tmp_path 里，看得到
    archive = tmp_path / "evil.zip"
    with zipfile.ZipFile(archive, "w") as z:
        z.writestr("../../evil.txt", b"bad")
        z.writestr("good.txt", b"good")
    out = tmp_path / "a" / "b" / "out"

    # 操作
    result = qifeng.extract(archive, out)

    # 核对：除了压缩包自己，所有文件都必须在 out/evil 里面
    assert result.state == "OK", result.why
    everything = [p for p in tmp_path.rglob("*") if p.is_file() and p != archive]
    outside = [p for p in everything if not p.is_relative_to(out / "evil")]
    assert outside == [], "有文件跑到外面去了"
    # 正常的文件不受影响
    assert (out / "evil" / "good.txt").read_bytes() == b"good"


# ---------- 示范 3：边界值 ----------
# 想验证：启封规定复制时最多往下 64 层，超过就报错。
# 为什么这样测：程序员常把「大于」写成「大于等于」，这种错只在临界点上才看得出来。
#   原来的测试只试了 70 层，就算规定被误改成 60 层，它照样通过。所以要测刚好 64 和刚好 65。
# parametrize 的意思是：同一条测试，换几组数据各跑一遍。

@pytest.mark.parametrize("level, expected", [
    (64, "OK"),        # 刚好到上限：可以
    (65, "FAILED"),    # 只超过一层：必须报错
])
def test_copy_depth_limit(qifeng, tmp_path, level, expected):
    # 准备：文件放在 src 往下第 level 层，所以中间有 level - 1 个文件夹
    src = tmp_path / "src"
    folder = src.joinpath(*["x"] * (level - 1))
    folder.mkdir(parents=True)
    (folder / "deep.txt").write_bytes(b"deep")
    dst = tmp_path / "dst"
    dst.mkdir()

    # 操作
    result = qifeng.copy(src, dst)

    # 核对
    assert result.state == expected, result.why
    if expected == "OK":
        assert read_all(dst / "src") == read_all(src)
    else:
        assert "太深" in result.why, "要因为太深而报错，不能是别的原因"
        assert list(dst.iterdir()) == [], "报错后不能留下复制了一半的东西"
    assert (folder / "deep.txt").read_bytes() == b"deep", "原来的文件不能动"
