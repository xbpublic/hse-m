from __future__ import annotations

import html
import json
import re
from pathlib import Path

import openpyxl


YES = "\u662f"
NO = "\u5426"

ROOT = Path(r"D:\CODING\hse-m")
XLSX = ROOT / "resource-detail-260527.xlsx"
HTML_PATH = ROOT / r"miniapp-auth-test\UEUI低保真原型\index-260527-v7.html"
V6_HTML_PATH = ROOT / r"miniapp-auth-test\UEUI低保真原型\index-260518-v6.html"
DOC_DIR = ROOT / r"miniapp-auth-test\UEUI设计文档\微信小程序端协作"
LOWFI_DIR = ROOT / r"miniapp-auth-test\UEUI低保真原型"


def clean(value) -> str:
    if value is None:
        return ""
    if isinstance(value, float) and value.is_integer():
        return str(int(value))
    return str(value).strip()


def split_lines(value) -> list[str]:
    return [part.strip() for part in clean(value).split("\n") if part and part.strip()]


def slug(text: str) -> str:
    mapping = {
        "器乐教学课": "yueqi",
        "舞蹈课": "dance",
        "体操课": "gymnastics",
        "太极课": "taiji",
        "合唱课": "chorus",
        "灵活课程": "flex-course",
        "棋牌教学": "chess-course",
        "乒乓球课": "pingpong-course",
        "台球课": "billiards-course",
        "美术类课程": "art-course",
        "书画类课程": "painting-calligraphy",
        "书法类课程": "calligraphy-course",
        "各种课程": "general-course",
        "歌唱演出": "singing-show",
        "棋牌比赛": "chess-match",
        "乒乓球比赛": "pingpong-match",
        "台球比赛": "billiards-match",
        "按摩服务": "massage-service",
        "理疗服务": "therapy-service",
        "讲座": "lecture",
        "演出": "show",
        "会议": "meeting",
        "美术讲座": "art-lecture",
        "书画类讲座": "painting-lecture",
        "保健服务": "health-service",
        "测评服务": "assessment-service",
        "训练服务": "training-service",
        "助眠": "sleep-aid",
        "参观": "visit",
        "音视频录制服务": "recording-service",
        "座谈会议": "seminar",
        "文化交流": "culture-exchange",
        "聚会": "gathering",
        "阅读": "reading",
        "各种讲座": "general-lecture",
    }
    if text in mapping:
        return mapping[text]
    return re.sub(r"[^a-zA-Z0-9]+", "-", text).strip("-") or "item"


def escape(value) -> str:
    return html.escape(str(value), quote=True)


def read_resources():
    wb = openpyxl.load_workbook(XLSX, data_only=True)
    ws = wb.active
    venues = []
    facilities = []
    current = None
    current_floor = ""

    for row in ws.iter_rows(min_row=2, values_only=True):
        (
            floor,
            num,
            name,
            open_member,
            need_reserve,
            cap,
            facility,
            facility_qty,
            facility_need,
            courses,
            activities,
            area,
            basic,
            detail,
            note,
        ) = row[:15]

        if clean(floor):
            current_floor = clean(floor)

        if num is not None and name is not None:
            current = {
                "floor": current_floor,
                "id": clean(num),
                "name": clean(name),
                "open": clean(open_member),
                "needReserve": clean(need_reserve),
                "capacity": clean(cap),
                "area": clean(area),
                "basic": clean(basic),
                "detail": clean(detail),
                "note": clean(note),
                "courses": split_lines(courses),
                "activities": split_lines(activities),
                "facilities": [],
            }
            venues.append(current)

        if current and clean(facility):
            item = {
                "venueId": current["id"],
                "venueName": current["name"],
                "floor": current["floor"],
                "name": clean(facility),
                "quantity": clean(facility_qty),
                "needReserve": clean(facility_need),
                "courses": split_lines(courses),
                "activities": split_lines(activities),
                "detail": clean(detail),
            }
            current["facilities"].append(item)
            facilities.append(item)

    open_venues = [v for v in venues if v["open"] == YES]
    reservable_venues = [v for v in open_venues if v["needReserve"] == YES]
    reservable_facilities = [
        f for f in facilities if f["needReserve"] == YES and f["name"] not in {"无", "可编辑"}
    ]
    non_reserve_facilities = [
        f for f in facilities if f["needReserve"] == NO and f["name"] not in {"无", "可编辑"}
    ]

    training_map = {}

    def add_training(name: str, kind: str, source: str, venue: str, floor: str):
        if not name:
            return
        key = (kind, name)
        training_map.setdefault(key, {"kind": kind, "name": name, "sources": []})
        location = f"{floor}{venue}"
        if source and source != venue:
            location += f" / {source}"
        if location not in training_map[key]["sources"]:
            training_map[key]["sources"].append(location)

    for venue in reservable_venues:
        for course in venue["courses"]:
            add_training(course, "课程", venue["name"], venue["name"], venue["floor"])
        for activity in venue["activities"]:
            add_training(activity, "活动/服务", venue["name"], venue["name"], venue["floor"])

    for facility in reservable_facilities:
        for course in facility["courses"]:
            add_training(course, "课程", facility["name"], facility["venueName"], facility["floor"])
        for activity in facility["activities"]:
            add_training(activity, "活动/服务", facility["name"], facility["venueName"], facility["floor"])

    training_items = []
    for idx, item in enumerate(sorted(training_map.values(), key=lambda x: (x["kind"], x["name"])), start=1):
        item["id"] = f"training-{slug(item['name'])}"
        item["num"] = idx
        training_items.append(item)

    venue_pages = []
    for idx, venue in enumerate(reservable_venues, start=8):
        venue["page"] = f"venue-{venue['id']}"
        venue["pageNo"] = f"02-{idx:02d}"
        venue_pages.append(venue)

    facility_pages = []
    start_fac = 8 + len(venue_pages)
    for idx, facility in enumerate(reservable_facilities, start=start_fac):
        facility["page"] = f"facility-{idx:02d}-{facility['venueId']}"
        facility["pageNo"] = f"02-{idx:02d}"
        facility_pages.append(facility)

    for idx, item in enumerate(training_items, start=4):
        item["pageNo"] = f"03-{idx:02d}"

    return {
        "open_venues": open_venues,
        "reservable_venues": reservable_venues,
        "reservable_facilities": reservable_facilities,
        "non_reserve_facilities": non_reserve_facilities,
        "training_items": training_items,
        "venue_pages": venue_pages,
        "facility_pages": facility_pages,
        "start_fac": start_fac,
    }


def write_resource_doc(data):
    lines = [
        "# 26-可预约资源原始信息说明-260527",
        "",
        "更新时间：2026-05-27",
        "",
        "## 1. 文档目的",
        "",
        "本文根据 `活动中心资源详表--V1.0--260527.xlsx` 整理活动中心可预约资源的原始信息，作为微信小程序端、PC 管理端和后台接口设计的共同数据基础。",
        "",
        "本文记录的是“资源台账与预约能力”，不等同于最终排班、排课或真实库存。正式上线时，管理员应在后台基于这些原始资源维护开放日期、时段、名额、课程期次和活动批次。",
        "",
        "## 2. 资源分类口径",
        "",
        "| 视角 | 分类 | 说明 |",
        "| --- | --- | --- |",
        "| 后台原始数据 | 场地 | 活动中心可开放房间或空间，例如舞蹈活动室、棋牌室、多功能厅。 |",
        "| 后台原始数据 | 设施 | 场地中需要单独管理的设备，例如乒乓球案、按摩床、认知评估系统。 |",
        "| 后台原始数据 | 课程 | 成体系、多次上课的课程能力，例如舞蹈课、书法类课程。 |",
        "| 后台原始数据 | 活动/服务 | 单次或短期活动、服务能力，例如讲座、按摩服务、测评服务。 |",
        "| 用户端入口 | 场地预约 | 合并展示场地和需要单独预约的设施，用户只理解为“我要预约一个可使用的地方或设备”。 |",
        "| 用户端入口 | 培训报名 | 合并展示课程、活动和服务，用户只理解为“我要参加课程、活动或服务”。 |",
        "",
        "## 3. 汇总统计",
        "",
        f"- 对会员开放场地：{len(data['open_venues'])} 个。",
        f"- 需要预约的场地：{len(data['reservable_venues'])} 个。",
        f"- 需要预约的设施：{len(data['reservable_facilities'])} 个。",
        f"- 不需要预约但可展示的设施：{len(data['non_reserve_facilities'])} 个。",
        f"- 从资源能力中归并出的培训类条目：{len(data['training_items'])} 个，其中包含课程、活动和服务能力。",
        "",
        "## 4. 需要预约的场地资源",
        "",
        "| 编号 | 楼层 | 场地资源名称 | 容量 | 面积m2 | 可开设课程 | 可开展活动/服务 | 基础设施 |",
        "| --- | --- | --- | --- | --- | --- | --- | --- |",
    ]
    for venue in data["reservable_venues"]:
        lines.append(
            f"| {venue['id']} | {venue['floor']} | {venue['name']} | {venue['capacity'] or '-'} | {venue['area'] or '-'} | {'、'.join(venue['courses']) or '-'} | {'、'.join(venue['activities']) or '-'} | {venue['basic'] or '-'} |"
        )

    lines.extend(
        [
            "",
            "## 5. 需要预约的设施资源",
            "",
            "| 所属场地编号 | 所属场地 | 楼层 | 设施资源 | 数量 | 可关联课程 | 可开展活动/服务 | 设施详情 |",
            "| --- | --- | --- | --- | --- | --- | --- | --- |",
        ]
    )
    for facility in data["reservable_facilities"]:
        lines.append(
            f"| {facility['venueId']} | {facility['venueName']} | {facility['floor']} | {facility['name']} | {facility['quantity'] or '-'} | {'、'.join(facility['courses']) or '-'} | {'、'.join(facility['activities']) or '-'} | {facility['detail'] or '-'} |"
        )

    lines.extend(
        [
            "",
            "## 6. 不需要预约但可展示的设施",
            "",
            "| 所属场地编号 | 所属场地 | 设施资源 | 数量 | 说明 |",
            "| --- | --- | --- | --- | --- |",
        ]
    )
    for facility in data["non_reserve_facilities"]:
        lines.append(
            f"| {facility['venueId']} | {facility['venueName']} | {facility['name']} | {facility['quantity'] or '-'} | 可在资源介绍中展示，默认不进入预约提交流程。 |"
        )

    lines.extend(
        [
            "",
            "## 7. 培训类资源能力",
            "",
            "下表来自场地和设施的“可开设课程”“可开展活动”字段。它表示活动中心具备开设这些课程、活动或服务的资源能力；真正上线时，还需要后台维护具体期次、日期、时段、老师、名额和报名条件。",
            "",
            "| 类型 | 名称 | 可使用场地或设施 | 低保真页面编号 |",
            "| --- | --- | --- | --- |",
        ]
    )
    for item in data["training_items"]:
        sources = "；".join(item["sources"][:6]) + (" 等" if len(item["sources"]) > 6 else "")
        lines.append(f"| {item['kind']} | {item['name']} | {sources} | {item['pageNo']} |")

    lines.extend(
        [
            "",
            "## 8. 后台接口字段建议",
            "",
            "### 场地与设施资源字段",
            "",
            "```text",
            "resourceId: 资源唯一编号，场地可使用房间编号，设施建议使用 venueId + facilityCode",
            "resourceType: venue / facility",
            "userCategory: venueBooking",
            "resourceName: 展示名称",
            "venueId: 所属场地编号",
            "venueName: 所属场地名称",
            "floor: 楼层",
            "capacity: 场地容量或设施数量",
            "area: 场地面积",
            "needReservation: 是否需要预约",
            "openToMember: 是否对会员开放",
            "availableCourses: 可开设课程能力",
            "availableActivities: 可开展活动或服务能力",
            "status: open / full / closed / maintenance",
            "imageUrl: 资源图片",
            "description: 资源说明",
            "```",
            "",
            "### 培训类资源字段",
            "",
            "```text",
            "trainingId: 课程、活动或服务唯一编号",
            "trainingType: course / activity / service",
            "trainingName: 名称",
            "sourceResourceIds: 可使用场地或设施",
            "scheduleType: multiSession / singleSession / shortTerm",
            "startDate/endDate: 期次周期",
            "scheduleText: 课表或活动时间说明",
            "teacherOrHost: 老师、讲师或服务人员",
            "locationText: 地点",
            "remainingQuota/totalQuota: 剩余名额和总名额",
            "requirements: 报名要求",
            "status: open / full / notStarted / closed",
            "```",
            "",
            "## 9. 用户端页面规则",
            "",
            "- 首页“预约”先进入 `02-06 预约分类选择`，用户只需在“场地预约”和“培训报名”之间选择。",
            "- `02-07 场地类资源列表` 合并展示可预约场地和可预约设施，列表项可以上下滑动。",
            "- 每个场地或设施均有独立低保真详情页，展示位置、容量或数量、预约规则、日期、时段、名额和提交按钮。",
            "- `03-03 培训类资源列表` 合并展示课程、活动和服务能力。",
            "- 培训类详情页必须明确：课程是一次报名、多次按课表上课；活动/服务是按单次或短期排期报名。",
            "- 访客可以浏览资源；正式提交预约或报名前需要注册为正式会员。",
            "",
        ]
    )

    (DOC_DIR / "26-可预约资源原始信息说明-260527.md").write_text("\n".join(lines), encoding="utf-8")


def list_item(page: str, tag: str, name: str, meta: str) -> str:
    return f"""<button class="resource-list-item" data-go="{escape(page)}">
                  <span class="tag blue">{escape(tag)}</span>
                  <strong>{escape(name)}</strong>
                  <small>{escape(meta)}</small>
                </button>"""


def detail_rows(rows: list[tuple[str, str]]) -> str:
    return "".join(
        f'<div class="info-row"><strong>{escape(key)}</strong><span>{escape(value or "-")}</span></div>'
        for key, value in rows
    )


def date_row() -> str:
    return """<div class="date-row">
                  <button class="date-btn active">今天<br>5/27</button>
                  <button class="date-btn">明天<br>5/28</button>
                  <button class="date-btn">周五<br>5/29</button>
                  <button class="date-btn">周六<br>5/30</button>
                  <button class="date-btn">周日<br>5/31</button>
                  <button class="date-btn">周一<br>6/1</button>
                  <button class="date-btn">周二<br>6/2</button>
                </div>"""


SLOT_HTML = """<div class="slot-grid fused">
                  <button class="slot-btn active" data-slot="08:30-09:30"><strong>08:30-09:30</strong><span>余 3 / 共 8</span></button>
                  <button class="slot-btn" data-slot="09:30-10:30"><strong>09:30-10:30</strong><span>余 5 / 共 8</span></button>
                  <button class="slot-btn" data-slot="10:30-11:30"><strong>10:30-11:30</strong><span>余 2 / 共 8</span></button>
                  <button class="slot-btn" data-slot="14:30-15:30"><strong>14:30-15:30</strong><span>余 4 / 共 8</span></button>
                  <button class="slot-btn disabled"><strong>15:30-16:30</strong><span>已满</span></button>
                  <button class="slot-btn" data-slot="16:30-17:30"><strong>16:30-17:30</strong><span>余 1 / 共 8</span></button>
                </div>"""


def build_new_pages(data) -> str:
    venue_list = "".join(
        list_item(
            venue["page"],
            "场地",
            f"{venue['id']} {venue['name']}",
            f"{venue['floor']} · 容量 {venue['capacity'] or '-'} 人 · {venue['area'] or '-'}m2",
        )
        for venue in data["venue_pages"]
    )
    facility_list = "".join(
        list_item(
            facility["page"],
            "设施/服务",
            facility["name"],
            f"{facility['floor']} · {facility['venueName']} · 数量 {facility['quantity'] or '-'}",
        )
        for facility in data["facility_pages"]
    )
    course_list = "".join(
        list_item(
            item["id"],
            item["kind"],
            item["name"],
            f"可用地点 {len(item['sources'])} 处 · {'多次课程' if item['kind'] == '课程' else '单次/短期'}",
        )
        for item in data["training_items"]
        if item["kind"] == "课程"
    )
    activity_list = "".join(
        list_item(
            item["id"],
            item["kind"],
            item["name"],
            f"可用地点 {len(item['sources'])} 处 · {'多次课程' if item['kind'] == '课程' else '单次/短期'}",
        )
        for item in data["training_items"]
        if item["kind"] != "课程"
    )

    pages = [
        f"""
        <section class="view" data-page="reserve-categories" data-title="02-06 预约分类选择">
          <div class="statusbar"><span>09:41</span><span class="sys"><i></i><i></i></span></div>
          <div class="topbar"><button class="back" data-go="home">‹</button><h1 class="page-title">选择预约类型</h1><div class="wechat-menu" aria-label="微信小程序菜单"><span class="wechat-dots"></span><span class="wechat-divider"></span><span class="wechat-circle"></span></div></div>
          <div class="content scroll">
            <div class="hero-card"><h2>您想预约什么？</h2><p>先分成两类，减少老年用户理解成本。场地和设备都在“场地预约”里，课程、活动和服务都在“培训报名”里。</p></div>
            <div class="category-grid">
              <button class="category-card" data-go="venue-list"><span class="category-icon">地</span><strong>场地预约</strong><small>活动室、棋牌室、乒乓球案、按摩椅等</small><em>{len(data['venue_pages']) + len(data['facility_pages'])} 项可预约资源</em></button>
              <button class="category-card" data-go="training-list"><span class="category-icon orange">课</span><strong>培训报名</strong><small>课程、讲座、比赛、服务体验等</small><em>{len(data['training_items'])} 项培训/活动能力</em></button>
            </div>
            <div class="route-badge">后台仍按场地、设施、课程、活动/服务精细管理；用户端入口只显示两大类。</div>
          </div>
          <footer class="bottom-actions" style="grid-template-columns:1fr;"><button class="btn home-emphasis" data-go="home">返回首页</button></footer>
        </section>

        <section class="view" data-page="venue-list" data-title="02-07 场地类资源列表">
          <div class="statusbar"><span>09:41</span><span class="sys"><i></i><i></i></span></div>
          <div class="topbar"><button class="back" data-go="reserve-categories">‹</button><h1 class="page-title">场地预约</h1><div class="wechat-menu" aria-label="微信小程序菜单"><span class="wechat-dots"></span><span class="wechat-divider"></span><span class="wechat-circle"></span></div></div>
          <div class="content scroll">
            <div class="route-badge">包含“场地”和需要单独预约的“设施”。列表可上下滑动，每项点击进入详情预约页。</div>
            <div class="section-head"><h3>场地</h3><span class="muted">{len(data['venue_pages'])} 项</span></div>
            <div class="resource-list-grid">{venue_list}</div>
            <div class="section-head"><h3>设施/服务设备</h3><span class="muted">{len(data['facility_pages'])} 项</span></div>
            <div class="resource-list-grid">{facility_list}</div>
          </div>
          <footer class="bottom-actions"><button class="btn" data-go="reserve-categories">返回分类</button><button class="btn home-emphasis" data-go="home">返回首页</button></footer>
        </section>

        <section class="view" data-page="training-list" data-title="03-03 培训类资源列表">
          <div class="statusbar"><span>09:41</span><span class="sys"><i></i><i></i></span></div>
          <div class="topbar"><button class="back" data-go="reserve-categories">‹</button><h1 class="page-title">培训报名</h1><div class="wechat-menu" aria-label="微信小程序菜单"><span class="wechat-dots"></span><span class="wechat-divider"></span><span class="wechat-circle"></span></div></div>
          <div class="content scroll">
            <div class="route-badge">本页是从资源详表整理出的课程、活动和服务能力。正式上线时，每一项还需要后台维护具体期次和名额。</div>
            <div class="section-head"><h3>课程</h3><span class="muted">{course_list.count('resource-list-item')} 项</span></div>
            <div class="resource-list-grid">{course_list}</div>
            <div class="section-head"><h3>活动/服务</h3><span class="muted">{activity_list.count('resource-list-item')} 项</span></div>
            <div class="resource-list-grid">{activity_list}</div>
          </div>
          <footer class="bottom-actions"><button class="btn" data-go="reserve-categories">返回分类</button><button class="btn home-emphasis" data-go="home">返回首页</button></footer>
        </section>
"""
    ]

    for venue in data["venue_pages"]:
        facilities = [
            f"{item['name']}({item['quantity']})"
            for item in venue["facilities"]
            if item["name"] not in {"无", "可编辑"}
        ]
        rows = [
            ("页面编号", venue["pageNo"]),
            ("资源类型", "场地"),
            ("位置", f"{venue['floor']} · 编号 {venue['id']}"),
            ("容量", f"{venue['capacity'] or '-'} 人"),
            ("面积", f"{venue['area'] or '-'} m2"),
            ("可开设课程", "、".join(venue["courses"])),
            ("可开展活动/服务", "、".join(venue["activities"])),
            ("场地基础设施", venue["basic"]),
            ("场内设施", "、".join(facilities)),
        ]
        pages.append(
            f"""
        <section class="view" data-page="{escape(venue['page'])}" data-title="{escape(venue['pageNo'] + ' ' + venue['name'])}">
          <div class="statusbar"><span>09:41</span><span class="sys"><i></i><i></i></span></div>
          <div class="topbar"><button class="back" data-go="venue-list">‹</button><h1 class="page-title">{escape(venue['name'])}</h1><div class="wechat-menu" aria-label="微信小程序菜单"><span class="wechat-dots"></span><span class="wechat-divider"></span><span class="wechat-circle"></span></div></div>
          <div class="content scroll">
            <section class="resource-main detail-hero"><div><span class="tag blue">场地</span><h2>{escape(venue['name'])}</h2><p>{escape(venue['floor'])} · 编号 {escape(venue['id'])}<br>点击时段后即可提交预约</p></div><div class="resource-count"><span><strong>{escape(venue['capacity'] or '-')}</strong>容量</span></div></section>
            <div class="card">{detail_rows(rows)}</div>
            <div class="card"><div class="section-head" style="margin-top:0;"><h3>选择日期</h3><button class="link" data-action="open-calendar">更多日期</button></div>{date_row()}<div class="section-head"><h3>选择时段</h3><span class="muted">示例余量</span></div>{SLOT_HTML}</div>
            <div class="route-badge" data-selection-summary>已选择：{escape(venue['name'])} / 今天 / 08:30-09:30</div>
          </div>
          <footer class="bottom-actions"><button class="btn" data-go="venue-list">返回列表</button><button class="btn home-emphasis" data-go="home">返回首页</button><button class="btn primary" data-action="confirm-reserve">确认预约</button></footer>
        </section>
"""
        )

    for facility in data["facility_pages"]:
        rows = [
            ("页面编号", facility["pageNo"]),
            ("资源类型", "设施/服务设备"),
            ("所属场地", f"{facility['venueId']} {facility['venueName']}"),
            ("位置", facility["floor"]),
            ("设施数量", facility["quantity"] or "-"),
            ("可关联课程", "、".join(facility["courses"])),
            ("可开展活动/服务", "、".join(facility["activities"])),
            ("设施详情", facility["detail"]),
        ]
        pages.append(
            f"""
        <section class="view" data-page="{escape(facility['page'])}" data-title="{escape(facility['pageNo'] + ' ' + facility['name'])}">
          <div class="statusbar"><span>09:41</span><span class="sys"><i></i><i></i></span></div>
          <div class="topbar"><button class="back" data-go="venue-list">‹</button><h1 class="page-title">{escape(facility['name'])}</h1><div class="wechat-menu" aria-label="微信小程序菜单"><span class="wechat-dots"></span><span class="wechat-divider"></span><span class="wechat-circle"></span></div></div>
          <div class="content scroll">
            <section class="resource-main detail-hero"><div><span class="tag">设施</span><h2>{escape(facility['name'])}</h2><p>{escape(facility['floor'])} · {escape(facility['venueName'])}<br>按时段预约，余量由后台计算</p></div><div class="resource-count"><span><strong>{escape(facility['quantity'] or '-')}</strong>数量</span></div></section>
            <div class="card">{detail_rows(rows)}</div>
            <div class="card"><div class="section-head" style="margin-top:0;"><h3>选择日期</h3><button class="link" data-action="open-calendar">更多日期</button></div>{date_row()}<div class="section-head"><h3>选择时段</h3><span class="muted">示例余量</span></div>{SLOT_HTML}</div>
            <div class="route-badge" data-selection-summary>已选择：{escape(facility['name'])} / 今天 / 08:30-09:30</div>
          </div>
          <footer class="bottom-actions"><button class="btn" data-go="venue-list">返回列表</button><button class="btn home-emphasis" data-go="home">返回首页</button><button class="btn primary" data-action="confirm-reserve">确认预约</button></footer>
        </section>
"""
        )

    for item in data["training_items"]:
        is_course = item["kind"] == "课程"
        schedule = "示例：按课程期报名，连续多次上课，报名成功后按课表参加" if is_course else "示例：按单次或短期排期报名，具体时间由后台发布"
        quota = "还可报名 8 人，共招 20 人" if is_course else "剩余 12 人，共 30 人"
        rows = [
            ("页面编号", item["pageNo"]),
            ("类型", item["kind"]),
            ("名称", item["name"]),
            ("可用地点", "；".join(item["sources"][:8]) + (" 等" if len(item["sources"]) > 8 else "")),
            ("报名方式", "一次报名，按课表上课" if is_course else "按活动或服务场次报名"),
            ("时间说明", schedule),
            ("名额", quota),
            ("说明", "本页来自资源详表能力字段，正式版需由后台生成具体期次。"),
        ]
        action = "confirm-course" if is_course else "confirm-reserve"
        button_text = "确认报名" if is_course else "确认预约"
        note = "课程报名成功后，不需要每节课重复预约。" if is_course else "活动/服务以具体发布场次为准，低保真仅示意报名路径。"
        pages.append(
            f"""
        <section class="view" data-page="{escape(item['id'])}" data-title="{escape(item['pageNo'] + ' ' + item['name'])}">
          <div class="statusbar"><span>09:41</span><span class="sys"><i></i><i></i></span></div>
          <div class="topbar"><button class="back" data-go="training-list">‹</button><h1 class="page-title">{escape(item['name'])}</h1><div class="wechat-menu" aria-label="微信小程序菜单"><span class="wechat-dots"></span><span class="wechat-divider"></span><span class="wechat-circle"></span></div></div>
          <div class="content scroll">
            <div class="course-hero"><span class="tag blue">{escape(item['kind'])}</span><h2>{escape(item['name'])}</h2><p>{escape(schedule)}</p></div>
            <div class="card">{detail_rows(rows)}</div>
            <div class="route-badge">{escape(note)}</div>
          </div>
          <footer class="bottom-actions"><button class="btn" data-go="training-list">返回列表</button><button class="btn home-emphasis" data-go="home">返回首页</button><button class="btn primary" data-action="{action}">{escape(button_text)}</button></footer>
        </section>
"""
        )

    return "".join(pages)


def patch_html(data):
    HTML_PATH.write_text(V6_HTML_PATH.read_text(encoding="utf-8"), encoding="utf-8")
    text = HTML_PATH.read_text(encoding="utf-8")
    text = text.replace("<title>微信小程序端低保真可点击原型</title>", "<title>微信小程序端低保真可点击原型 v7</title>")
    text = text.replace("<h1>微信小程序端低保真原型 v6</h1>", "<h1>微信小程序端低保真原型 v7</h1>")
    text = text.replace(
        "用于检查 UE 页面完整性、跳转路径和业务状态。v6 聚焦融合式时段、课程页一屏化和访客课程报名注册回跳。",
        "用于检查 UE 页面完整性、跳转路径和业务状态。v7 在 v6 基础上补齐资源分类入口、场地类资源列表、培训类资源列表和每个资源的详情示意页。",
    )
    text = text.replace(
        '        <button data-go="visitor-reserve">02-05 访客预约：当天资源</button>\n        <button data-go="course">03-01 预约：课程类资源</button>',
        '        <button data-go="visitor-reserve">02-05 访客预约：当天资源</button>\n        <button data-go="reserve-categories">02-06 预约分类选择</button>\n        <button data-go="venue-list">02-07 场地类资源列表</button>\n        <button data-go="course">03-01 预约：课程类资源</button>',
    )
    text = text.replace(
        '        <button data-go="course-success">03-02 课程报名成功</button>\n        <button data-go="my">04-01 我的</button>',
        '        <button data-go="course-success">03-02 课程报名成功</button>\n        <button data-go="training-list">03-03 培训类资源列表</button>\n        <button data-go="my">04-01 我的</button>',
    )
    text = text.replace('<div class="card" data-go="reserve"><strong>浏览资源</strong>', '<div class="card" data-go="reserve-categories"><strong>浏览资源</strong>')
    text = text.replace('<button class="link" data-go="reserve">全部</button>', '<button class="link" data-go="reserve-categories">全部</button>')
    text = text.replace('data-go="reserve"><b>＋</b>预约', 'data-go="reserve-categories"><b>＋</b>预约')
    text = text.replace('data-go="visitor-reserve"><b>＋</b>预约', 'data-go="reserve-categories"><b>＋</b>预约')

    css = """

    .category-grid {
      display: grid;
      gap: 14px;
      margin-top: 16px;
    }

    .category-card {
      min-height: 150px;
      border: 1px solid rgba(14, 17, 64, 0.12);
      border-radius: 16px;
      background: #fff;
      color: var(--blue);
      text-align: left;
      padding: 18px;
      display: grid;
      gap: 8px;
      box-shadow: 0 12px 28px rgba(14, 17, 64, 0.08);
    }

    .category-card strong {
      font-size: 22px;
      line-height: 1.2;
    }

    .category-card small,
    .category-card em,
    .resource-list-item small {
      color: var(--muted);
      font-size: 13px;
      line-height: 1.45;
      font-style: normal;
    }

    .category-icon {
      width: 46px;
      height: 46px;
      border-radius: 14px;
      display: grid;
      place-items: center;
      background: var(--blue);
      color: #fff;
      font-size: 20px;
      font-weight: 900;
    }

    .category-icon.orange {
      background: var(--orange);
    }

    .resource-list-grid {
      display: grid;
      grid-template-columns: 1fr 1fr;
      gap: 10px;
    }

    .resource-list-item {
      min-height: 126px;
      border: 1px solid var(--line);
      border-radius: 14px;
      background: #fff;
      color: var(--blue);
      text-align: left;
      padding: 12px;
      display: grid;
      align-content: start;
      gap: 8px;
    }

    .resource-list-item strong {
      font-size: 16px;
      line-height: 1.25;
    }

    .detail-hero {
      margin-bottom: 12px;
    }

    .course-hero {
      border-radius: 18px;
      padding: 18px;
      background: var(--blue);
      color: #fff;
      margin-bottom: 12px;
    }

    .course-hero h2 {
      margin: 8px 0;
      font-size: 24px;
      line-height: 1.2;
    }

    .course-hero p {
      margin: 0;
      color: rgba(255,255,255,0.86);
      line-height: 1.5;
      font-size: 14px;
    }
"""
    text = text.replace("\n    @media (max-width: 1120px) {", css + "\n    @media (max-width: 1120px) {")
    text = text.replace('\n        <section class="view" data-page="course">', build_new_pages(data) + '\n        <section class="view" data-page="course">')
    text = text.replace(
        "      'visitor-reserve': '02-05 访客预约：当天资源',\n      course: '03-01 预约：课程类资源',",
        "      'visitor-reserve': '02-05 访客预约：当天资源',\n      'reserve-categories': '02-06 预约分类选择',\n      'venue-list': '02-07 场地类资源列表',\n      course: '03-01 预约：课程类资源',",
    )
    text = text.replace(
        "      'course-success': '03-02 课程报名成功',\n      my: '04-01 我的',",
        "      'course-success': '03-02 课程报名成功',\n      'training-list': '03-03 培训类资源列表',\n      my: '04-01 我的',",
    )
    text = text.replace(
        "    function go(page) {\n      if (!pageTitles[page]) return;\n      currentPage = page;",
        "    function pageTitle(page) {\n      return pageTitles[page] || document.querySelector(`.view[data-page=\"${page}\"]`)?.dataset.title || '';\n    }\n\n    function go(page) {\n      const title = pageTitle(page);\n      if (!title) return;\n      currentPage = page;",
    )
    text = text.replace(
        "document.getElementById('routeNote').textContent = '当前页面：' + pageTitles[page];",
        "document.getElementById('routeNote').textContent = '当前页面：' + title;",
    )
    text = text.replace(
        """      if (slotTarget && !slotTarget.classList.contains('disabled')) {
        selectedSlot = slotTarget.dataset.slot;
        document.querySelectorAll('[data-slot]').forEach(btn => btn.classList.remove('active'));
        slotTarget.classList.add('active');
        document.getElementById('slotSummary').textContent = '已选择：乒乓球案 / 今天 / ' + selectedSlot;
        return;
      }""",
        """      if (slotTarget && !slotTarget.classList.contains('disabled')) {
        selectedSlot = slotTarget.dataset.slot;
        const currentView = slotTarget.closest('.view');
        currentView.querySelectorAll('[data-slot]').forEach(btn => btn.classList.remove('active'));
        slotTarget.classList.add('active');
        const summary = currentView.querySelector('[data-selection-summary]') || document.getElementById('slotSummary');
        if (summary) {
          const title = currentView.querySelector('.page-title')?.textContent || '当前资源';
          summary.textContent = '已选择：' + title + ' / 今天 / ' + selectedSlot;
        }
        return;
      }""",
    )
    text = text.replace("go(pageTitles[initial] ? initial : 'first-entry');", "go(pageTitle(initial) ? initial : 'first-entry');")
    text = text.replace(
        "v6 修正：02-01/02-04/02-05 采用融合式时段；03-01 压缩到一屏信息；访客点课程报名先注册、再回到课程页继续报名。",
        "v7 修正：在 v6 基础上新增预约分类、场地类资源列表、培训类资源列表，并为资源详表中的可预约资源生成详情示意页。",
    )
    text = text.replace(
        "<li>单次预约：场地/设施/活动，包含多时段选择。</li>",
        "<li>预约入口先进入分类选择：场地预约、培训报名。</li>\n        <li>场地类预约：覆盖资源详表中的可预约场地和设施。</li>",
    )

    HTML_PATH.write_text(text, encoding="utf-8")


def write_readme_and_record(data):
    readme = [
        "# 微信小程序端低保真可点击原型 260527-v7",
        "",
        "更新时间：2026-05-27",
        "",
        "## 1. 原型入口",
        "",
        "```text",
        str(HTML_PATH).replace("\\", "/"),
        "```",
        "",
        "上一版本：",
        "",
        "```text",
        str(V6_HTML_PATH).replace("\\", "/"),
        "```",
        "",
        "v7 保留 v6 的所有已有页面编号和含义，在此基础上补齐活动中心资源详表对应的资源分类、资源列表和资源详情示意页。",
        "",
        "## 2. 本版本新增重点",
        "",
        "| 新增页面 | 用途 |",
        "| --- | --- |",
        "| `02-06 预约分类选择` | 首页点击预约后先进入两大类：场地预约、培训报名。 |",
        "| `02-07 场地类资源列表` | 合并展示可预约场地和可预约设施，列表项每行两个，可上下滑动。 |",
        "| `02-08` 起 | 每个可预约场地和设施生成一个详情预约示意页。 |",
        "| `03-03 培训类资源列表` | 合并展示课程、活动和服务能力。 |",
        "| `03-04` 起 | 每个培训类能力生成一个报名或预约示意页。 |",
        "",
        "## 3. 数据来源",
        "",
        "```text",
        "D:/汉海25/03、银发/4、设计开发/0、需求及要求/活动中心资源详表--V1.0--260527.xlsx",
        "```",
        "",
        "解析结果：",
        "",
        f"- 需要预约的场地：{len(data['reservable_venues'])} 个。",
        f"- 需要预约的设施：{len(data['reservable_facilities'])} 个。",
        f"- 培训类资源能力：{len(data['training_items'])} 个。",
        "",
        "对应详细说明文档：",
        "",
        "```text",
        str(DOC_DIR / "26-可预约资源原始信息说明-260527.md").replace("\\", "/"),
        "```",
        "",
        "## 4. 页面编号说明",
        "",
        "- 原 `00-01` 至 `06-02` 页面编号不变。",
        "- 新增单次预约类页面继续使用 `02-*`。",
        "- 新增培训类页面继续使用 `03-*`。",
        "- V7 的资源详情页主要用于低保真资源覆盖检查，不代表最终上线时必须每个资源都有独立物理页面文件；前端可用同一个详情页模板按 `resourceId` 渲染。",
        "",
        "## 5. 用户端分类口径",
        "",
        "| 用户入口 | 包含内容 |",
        "| --- | --- |",
        "| 场地预约 | 场地、需要预约的设施、需要预约的服务设备。 |",
        "| 培训报名 | 多节课程、单次或短期活动、服务体验。 |",
        "",
        "## 6. 保留规则",
        "",
        "- 课程和单次预约仍然分开处理。",
        "- 访客仍然可以浏览资源，但正式提交前需要注册为会员。",
        "- 场地类详情页仍使用融合式 6 时段示意。",
        "- 培训类详情页明确“资源能力”和“正式排期”是两层数据。",
        "",
        "## 7. 后续建议",
        "",
        "- 后台应基于 `26-可预约资源原始信息说明-260527.md` 建立资源台账接口。",
        "- 前端可先实现两个列表页和一个通用详情模板，不必为每个资源写独立页面代码。",
        "- Figma 精修稿后续应把 `02-06`、`02-07`、`03-03` 纳入视觉设计范围。",
        "",
    ]
    (LOWFI_DIR / "README-260527-v7.md").write_text("\n".join(readme), encoding="utf-8")

    start_fac = data["start_fac"]
    record = [
        "# 27-低保真v7资源页面扩展记录-260527",
        "",
        "更新时间：2026-05-27",
        "",
        "## 1. 本次变更",
        "",
        "- 基于 `index-260518-v6.html` 生成 `index-260527-v7.html`。",
        "- 首页“预约”入口改为先进入 `02-06 预约分类选择`。",
        "- 新增 `02-07 场地类资源列表`，覆盖可预约场地和可预约设施。",
        "- 新增 `03-03 培训类资源列表`，覆盖资源详表中的课程、活动和服务能力。",
        "- 为资源详表中的每个可预约资源生成低保真详情示意页。",
        "",
        "## 2. 新增页面范围",
        "",
        "| 范围 | 数量 | 说明 |",
        "| --- | ---: | --- |",
        f"| `02-08` 至 `02-{7 + len(data['venue_pages']):02d}` | {len(data['venue_pages'])} | 可预约场地详情页 |",
        f"| `02-{start_fac:02d}` 至 `02-{start_fac + len(data['facility_pages']) - 1:02d}` | {len(data['facility_pages'])} | 可预约设施详情页 |",
        f"| `03-04` 至 `03-{3 + len(data['training_items']):02d}` | {len(data['training_items'])} | 培训类能力详情页 |",
        "",
        "## 3. 设计含义",
        "",
        "V7 的新增详情页是低保真覆盖页，用于确认资源分类、资源字段、详情页信息层级和预约入口是否完整。前端实现时建议采用通用模板，而不是为每个资源创建重复代码。",
        "",
        "## 4. 需要进入 Figma 的新增页面",
        "",
        "- `02-06 预约分类选择`。",
        "- `02-07 场地类资源列表`。",
        "- `03-03 培训类资源列表`。",
        "- 通用场地/设施详情页模板。",
        "- 通用培训/活动/服务详情页模板。",
        "",
    ]
    (DOC_DIR / "27-低保真v7资源页面扩展记录-260527.md").write_text("\n".join(record), encoding="utf-8")


def main():
    data = read_resources()
    write_resource_doc(data)
    patch_html(data)
    write_readme_and_record(data)
    print(
        json.dumps(
            {
                "venues": len(data["venue_pages"]),
                "facilities": len(data["facility_pages"]),
                "training": len(data["training_items"]),
                "html": str(HTML_PATH),
            },
            ensure_ascii=False,
            indent=2,
        )
    )


if __name__ == "__main__":
    main()
