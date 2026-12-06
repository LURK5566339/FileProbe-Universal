# 让 APK 可重现：把每个条目的时间戳统一成 1980-01-01，压缩方式保持不变。
# 用法：python3 normalize_zip.py 输入.apk 输出.apk
import sys
import zipfile

def main(src, dst):
    with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dst, "w") as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            item = zipfile.ZipInfo(info.filename, date_time=(1980, 1, 1, 0, 0, 0))
            item.compress_type = info.compress_type
            item.external_attr = info.external_attr
            item.internal_attr = info.internal_attr
            item.create_system = 0
            zout.writestr(item, data)

if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
