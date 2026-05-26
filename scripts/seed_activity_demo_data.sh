#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-https://hselgb.hanhai.bj.cn}"
ADMIN_USERNAME="${ADMIN_USERNAME:-admin}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-Admin@123456}"
START_OFFSET_DAYS="${START_OFFSET_DAYS:-1}"
DAYS_AHEAD="${DAYS_AHEAD:-28}"
RUN_TAG="${RUN_TAG:-$(date +%Y%m%d%H%M%S)}"
END_OFFSET_DAYS=$((START_OFFSET_DAYS + DAYS_AHEAD - 1))

BUILDING_CODE="SD-${RUN_TAG}"
BUILDING_NAME="验收造数楼栋-${RUN_TAG}"
BUILDING_ADDRESS="用于预约与提醒验收的临时楼栋"
TEMPLATE_CODE="TMP-${RUN_TAG}"
TEMPLATE_NAME="预约验收模板-${RUN_TAG}"
START_DATE="$(date -d "+${START_OFFSET_DAYS} day" +%F)"
END_DATE="$(date -d "+${END_OFFSET_DAYS} day" +%F)"

declare -a SLOT_NAMES=("晨练" "午课" "晚课")
declare -a SLOT_STARTS=("09:00" "14:00" "18:30")
declare -a SLOT_ENDS=("10:30" "15:30" "20:00")
declare -a VENUE_FLOORS=(1 2 3)
declare -a VENUE_ROOMS=("A101" "B201" "C301")
declare -a VENUE_CAPACITIES=(18 24 30)
declare -a VENUE_TYPES=("ACTIVITY" "ACTIVITY" "ACTIVITY")

command -v curl >/dev/null 2>&1 || { echo "缺少 curl，请先安装 curl"; exit 1; }
command -v python3 >/dev/null 2>&1 || { echo "缺少 python3，请先安装 python3"; exit 1; }

echo "== 登录管理员 =="
LOGIN_JSON="$(curl -sS -X POST "${BASE_URL}/api/auth/login" -H "Content-Type: application/json" --data-raw "{\"username\":\"${ADMIN_USERNAME}\",\"password\":\"${ADMIN_PASSWORD}\"}")"
TOKEN="$(python3 - "$LOGIN_JSON" <<'PY'
import json, sys
payload = json.loads(sys.argv[1])
print(payload.get("data", {}).get("token", "") or "")
PY
)"

if [[ -z "${TOKEN}" ]]; then
  echo "管理员登录失败，返回内容："
  echo "${LOGIN_JSON}"
  exit 1
fi

api_get() {
  local path="$1"
  curl -sS -X GET "${BASE_URL}${path}" -H "Authorization: Bearer ${TOKEN}"
}

api_post() {
  local path="$1"
  local body="$2"
  curl -sS -X POST "${BASE_URL}${path}" -H "Authorization: Bearer ${TOKEN}" -H "Content-Type: application/json" --data-raw "${body}"
}

json_value() {
  local json="$1"
  local path="$2"
  python3 - "$json" "$path" <<'PY'
import json, sys
payload = json.loads(sys.argv[1])
path = sys.argv[2].split(".")
obj = payload
for part in path:
    if isinstance(obj, list):
        obj = obj[int(part)]
    else:
        obj = obj.get(part)
    if obj is None:
        break
if obj is None:
    print("")
elif isinstance(obj, (dict, list)):
    print(json.dumps(obj, ensure_ascii=False))
else:
    print(obj)
PY
}

echo "== 创建楼栋 =="
BUILDING_BODY=$(cat <<EOF
{
  "buildingCode": "${BUILDING_CODE}",
  "buildingName": "${BUILDING_NAME}",
  "campusCode": "MAIN",
  "address": "${BUILDING_ADDRESS}",
  "floorCount": 5,
  "status": 1,
  "description": "脚本自动创建的楼栋，用于预约与微信通知验收"
}
EOF
)
BUILDING_JSON="$(api_post "/api/admin/buildings" "${BUILDING_BODY}")"
BUILDING_ID="$(json_value "${BUILDING_JSON}" "data.id")"
if [[ -z "${BUILDING_ID}" ]]; then
  echo "创建楼栋失败："
  echo "${BUILDING_JSON}"
  exit 1
fi
echo "buildingId=${BUILDING_ID}"

echo "== 创建场地 =="
VENUE_IDS=()
for i in "${!SLOT_NAMES[@]}"; do
  VENUE_CODE_SUFFIX="${RUN_TAG}-${i}"
  VENUE_BODY=$(cat <<EOF
{
  "buildingId": ${BUILDING_ID},
  "floorNo": ${VENUE_FLOORS[$i]},
  "floorLabel": "${VENUE_FLOORS[$i]}层",
  "roomNo": "${VENUE_ROOMS[$i]}",
  "doorplateNo": "${VENUE_ROOMS[$i]}-${RUN_TAG}",
  "name": "验收场地-${SLOT_NAMES[$i]}-${RUN_TAG}",
  "type": "${VENUE_TYPES[$i]}",
  "capacity": ${VENUE_CAPACITIES[$i]},
  "location": "脚本创建的${SLOT_NAMES[$i]}场地",
  "openTime": "08:00",
  "closeTime": "20:30",
  "status": 1,
  "description": "脚本自动创建的${SLOT_NAMES[$i]}场地",
  "supportsRecurring": 1
}
EOF
)
  VENUE_JSON="$(api_post "/api/venues" "${VENUE_BODY}")"
  VENUE_ID="$(json_value "${VENUE_JSON}" "data.id")"
  if [[ -z "${VENUE_ID}" ]]; then
    echo "创建场地失败："
    echo "${VENUE_JSON}"
    exit 1
  fi
  VENUE_IDS+=("${VENUE_ID}")
  echo "venue[$i]=${VENUE_ID}"
done

echo "== 创建活动模板 =="
TEMPLATE_BODY=$(cat <<EOF
{
  "templateCode": "${TEMPLATE_CODE}",
  "name": "${TEMPLATE_NAME}",
  "category": "ACCEPTANCE",
  "tags": "预约,验收,通知,真机",
  "description": "用于真机验收一预约一通知流程的脚本模板",
  "notice": "请提前到场签到",
  "defaultCapacity": 30,
  "defaultDurationMinutes": 90,
  "allowWaiting": 1,
  "allowUserTimeConflict": 0,
  "bookingOpenMinutesBefore": 43200,
  "bookingCloseMinutesBefore": 0,
  "cancelDeadlineMinutesBefore": 0,
  "status": 1
}
EOF
)
TEMPLATE_JSON="$(api_post "/api/admin/activity-templates" "${TEMPLATE_BODY}")"
TEMPLATE_ID="$(json_value "${TEMPLATE_JSON}" "data.id")"
if [[ -z "${TEMPLATE_ID}" ]]; then
  echo "创建活动模板失败："
  echo "${TEMPLATE_JSON}"
  exit 1
fi
echo "templateId=${TEMPLATE_ID}"

echo "== 创建未来课程 =="
TOTAL_GENERATED=0
for i in "${!SLOT_NAMES[@]}"; do
  PLAN_TITLE="预约验收-${SLOT_NAMES[$i]}-${RUN_TAG}"
  PLAN_BODY=$(cat <<EOF
{
  "templateId": ${TEMPLATE_ID},
  "title": "${PLAN_TITLE}",
  "venueId": ${VENUE_IDS[$i]},
  "startDate": "${START_DATE}",
  "endDate": "${END_DATE}",
  "startClock": "${SLOT_STARTS[$i]}",
  "endClock": "${SLOT_ENDS[$i]}",
  "daysOfWeek": [1,2,3,4,5,6,7],
  "capacityTotal": ${VENUE_CAPACITIES[$i]},
  "allowWaiting": 1,
  "bookingOpenMinutesBefore": 43200,
  "bookingCloseMinutesBefore": 0,
  "cancelDeadlineMinutesBefore": 0,
  "publishStatus": "PUBLISHED",
  "instructorName": "验收老师",
  "organizerName": "脚本造数",
  "notice": "脚本自动创建：${SLOT_NAMES[$i]}",
  "remark": "seed run ${RUN_TAG} slot ${i}",
  "skipConflicts": true,
  "clientRequestId": "seed-${RUN_TAG}-plan-${i}"
}
EOF
)
  PLAN_JSON="$(api_post "/api/admin/activity-plans/recurring" "${PLAN_BODY}")"
  PLAN_ID="$(json_value "${PLAN_JSON}" "data.planId")"
  GENERATED_COUNT="$(json_value "${PLAN_JSON}" "data.generatedCount")"
  SKIPPED_COUNT="$(json_value "${PLAN_JSON}" "data.skippedCount")"
  TOTAL_GENERATED=$((TOTAL_GENERATED + ${GENERATED_COUNT:-0}))
  echo "plan[$i]=planId:${PLAN_ID} generated:${GENERATED_COUNT:-0} skipped:${SKIPPED_COUNT:-0}"
done

echo "== 完成 =="
echo "runTag=${RUN_TAG}"
echo "buildingId=${BUILDING_ID}"
echo "templateId=${TEMPLATE_ID}"
echo "venueIds=${VENUE_IDS[*]}"
echo "startDate=${START_DATE}"
echo "endDate=${END_DATE}"
echo "totalGenerated=${TOTAL_GENERATED}"
echo "说明：默认从明天开始生成 28 天的 3 组课程；如要从今天开始，执行前设置 START_OFFSET_DAYS=0。"
