# -*- coding: utf-8 -*-
"""生成 assets/device_models.json：机型代号 → 中文市场名称。

数据源：https://github.com/KHwang9883/MobileModels 的 brands/*.md
用法：
    python tools/build_device_models.py            # 优先用本地缓存，缺失时联网下载
    python tools/build_device_models.py --refresh  # 强制重新下载
"""

import json
import os
import re
import sys
import urllib.request

BASE = "https://raw.githubusercontent.com/KHwang9883/MobileModels/master/brands/"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(ROOT, "tools", "cache", "brands")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "device_models.json")

# (文件, 品牌中文前缀)。中文表排在前面，优先采用。
SOURCES = [
    ("xiaomi.md", "小米"),
    ("xiaomi_cn.md", "小米"),
    ("xiaomi-wear.md", "小米"),
    ("oneplus.md", "一加"),
    ("oppo_cn.md", "OPPO"),
    ("vivo_cn.md", "vivo"),
    ("honor_cn.md", "荣耀"),
    ("huawei_cn.md", "华为"),
    ("realme_cn.md", "真我"),
    ("samsung_cn.md", "三星"),
    ("nubia_cn.md", "努比亚"),
    ("meizu.md", "魅族"),
    ("lenovo_cn.md", "联想"),
    ("motorola_cn.md", "摩托罗拉"),
    ("nokia_cn.md", "诺基亚"),
    ("sony_cn.md", "索尼"),
    ("sony.md", "索尼"),
    ("asus_cn.md", "华硕"),
    ("blackshark.md", "黑鲨"),
    ("coolpad.md", "酷派"),
    ("letv.md", "乐视"),
    ("smartisan.md", "坚果"),
    ("360shouji.md", "360"),
    ("google.md", "谷歌"),
    ("nothing.md", "Nothing"),
    ("zte_cn.md", "中兴"),
    ("mitv_cn.md", "小米电视"),
    ("zhixuan.md", "运营商定制"),
    ("apple_cn.md", "苹果"),
    # 海外表放最后，只补齐中文表没有的代号
    ("xiaomi_en.md", "小米"),
    ("oneplus_en.md", "一加"),
    ("oppo_global_en.md", "OPPO"),
    ("vivo_global_en.md", "vivo"),
    ("honor_global_en.md", "荣耀"),
    ("huawei_global_en.md", "华为"),
    ("realme_global_en.md", "真我"),
    ("samsung_global_en.md", "三星"),
    ("nubia_global_en.md", "努比亚"),
    ("meizu_en.md", "魅族"),
    ("asus_en.md", "华硕"),
    ("blackshark_en.md", "黑鲨"),
    ("apple_all.md", "苹果"),
    ("apple_all_en.md", "苹果"),
    ("mitv_global_en.md", "小米电视"),
]

LINE = re.compile(r"^((?:`[^`]+`\s*)+):\s*(.+)$")

SUFFIXES = [
    "全网通版", "移动版", "联通版", "电信版", "公开版", "国行版", "国际版",
    "港版", "台版", "印度版", "欧洲版", "北美版", "日版", "韩版", "拉丁版",
    "俄罗斯版", "东南亚版", "中东版", "巴西版", "澳洲版", "非洲版",
    "T-Mobile 版", "Sprint 版", "Verizon 版", "AT&T 版", "T-Mobile版",
    "Global", "China", "India", "Europe", "Korea", "Japan", "USA",
    "International", "Chinese", "Global Version", "China Version",
]

BRAND_WORDS = [
    "小米", "红米", "一加", "OPPO", "vivo", "荣耀", "华为", "真我", "三星",
    "努比亚", "魅族", "联想", "摩托罗拉", "诺基亚", "索尼", "华硕", "黑鲨",
    "酷派", "乐视", "坚果", "360", "谷歌", "Nothing", "中兴", "苹果", "iPhone",
    "iPad", "Mac", "Galaxy", "小米电视",
]

TRAILING_PAREN = re.compile(r"\s*[（(][^）)]*[）)]\s*$")

REGION_PAREN = re.compile(
    r"\s*[（(](?:Global|China|India|Europe|Korea|Japan|USA|International|"
    r"Chinese|Global Version|China Version)[）)]",
    re.IGNORECASE,
)

# 数据源里部分条目自带英文品牌名，前缀中文品牌前要先去掉，避免「小米 Xiaomi 17」
EN_BRAND_PREFIX = {
    "小米": ["Xiaomi", "MI"],
    "红米": ["Redmi", "Xiaomi"],
    "一加": ["OnePlus"],
    "OPPO": ["OPPO"],
    "vivo": ["vivo"],
    "荣耀": ["HONOR", "Honor"],
    "华为": ["HUAWEI", "Huawei"],
    "真我": ["realme", "Realme"],
    "三星": ["Samsung"],
    "努比亚": ["Nubia", "nubia"],
    "魅族": ["MEIZU", "Meizu"],
    "联想": ["Lenovo"],
    "摩托罗拉": ["Motorola", "motorola"],
    "诺基亚": ["Nokia"],
    "索尼": ["Sony", "SONY"],
    "华硕": ["ASUS", "Asus"],
    "黑鲨": ["Black Shark", "BlackShark"],
    "中兴": ["ZTE"],
    "苹果": ["Apple"],
    "谷歌": ["Google"],
    "小米电视": ["Xiaomi"],
}

# 子品牌别名：小米表里混有红米、华为表里混有荣耀
SUB_BRAND = [
    ("Redmi", "红米"),
    ("HONOR", "荣耀"),
    ("Honor", "荣耀"),
]


def strip_brand_prefix(name, brand):
    for word in EN_BRAND_PREFIX.get(brand, []):
        if name.lower().startswith(word.lower() + " "):
            return name[len(word):].strip()
        if name.lower() == word.lower():
            return ""
    return name



def fetch(name, refresh=False):
    os.makedirs(CACHE, exist_ok=True)
    path = os.path.join(CACHE, name)
    if not refresh and os.path.isfile(path) and os.path.getsize(path) > 0:
        with open(path, encoding="utf-8") as f:
            return f.read()
    req = urllib.request.Request(BASE + name, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(req, timeout=40) as resp:
        text = resp.read().decode("utf-8")
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    return text


def clean_name(raw, brand):
    name = raw.strip()
    name = REGION_PAREN.sub("", name)
    # 多版本用 / 分隔，取第一个
    if " / " in name:
        name = name.split(" / ")[0].strip()
    if "/" in name and len(name.split("/")) > 1:
        name = name.split("/")[0].strip()
    changed = True
    while changed:
        changed = False
        for suffix in SUFFIXES:
            if name.endswith(" " + suffix):
                name = name[: -len(suffix) - 1].strip()
                changed = True
            elif name.endswith(suffix) and name != suffix:
                name = name[: -len(suffix)].strip()
                changed = True
    name = strip_brand_prefix(name, brand)
    for english, chinese in SUB_BRAND:
        if name.lower().startswith(english.lower() + " "):
            name = chinese + name[len(english):]
            break
    # 兜底：数据源里 REDMI 常写成全大写，避免出现「小米 REDMI K80」
    name = re.sub(r"^(?:REDMI|Redmi|redmi)\s+", "红米 ", name)
    name = REGION_PAREN.sub("", name)
    name = re.sub(r"\s+", " ", name).strip(" -_")
    if not name:
        return ""
    if brand == "三星" and name.startswith("Galaxy"):
        return "三星 " + name
    if brand and not any(name.startswith(w) for w in BRAND_WORDS):
        name = brand + " " + name
    return name


def main():
    refresh = "--refresh" in sys.argv
    mapping = {}
    stats = []
    for filename, brand in SOURCES:
        try:
            text = fetch(filename, refresh)
        except Exception as exc:  # noqa: BLE001
            print(f"跳过 {filename}: {exc}")
            continue
        count = 0
        for line in text.splitlines():
            line = line.strip()
            if not line.startswith("`"):
                continue
            match = LINE.match(line)
            if not match:
                continue
            codes = re.findall(r"`([^`]+)`", match.group(1))
            name = clean_name(match.group(2), brand)
            if not name:
                continue
            for code in codes:
                key = code.strip().upper()
                if not key or len(key) > 32:
                    continue
                if key in mapping:
                    continue
                mapping[key] = name
                count += 1
        stats.append((filename, count))

    # 少量手工补齐：公开渠道常见的 2025–2026 机型中文化别名
    supplement = {
        "PLZ110": "一加 15T",
        "PJZ110": "一加 13",
        "PKR110": "一加 Ace 5 Pro",
        "PKG110": "一加 Ace 5",
        "25113PN0EC": "小米 17",
        "2509FPN0BC": "小米 17 Pro Max",
        "2511DPN0EC": "小米 17 Pro",
        "2410DPN6CC": "小米 15 Pro",
        "24129PN74C": "小米 15",
        "23127PN0CC": "小米 14",
        "2311DRK48C": "红米 K70E",
        "SM-S938B": "三星 Galaxy S25 Ultra",
        "SM-S936B": "三星 Galaxy S25+",
        "SM-S931B": "三星 Galaxy S25",
        "SM-S942B": "三星 Galaxy S25 Edge",
    }
    for key, name in supplement.items():
        mapping.setdefault(key, name)

    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(mapping, f, ensure_ascii=False, separators=(",", ":"), sort_keys=True)

    total = len(mapping)
    print(f"写入 {OUT}")
    print(f"条目 {total}，文件 {os.path.getsize(OUT)} 字节")
    for filename, count in stats:
        print(f"  {filename}: {count}")


if __name__ == "__main__":
    main()
