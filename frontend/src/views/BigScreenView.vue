<template>
  <div class="bigscreen-page">
    <header class="bigscreen-head">
      <div>
        <p>大屏演示管理</p>
        <h2>现场展示内容</h2>
      </div>
      <button type="button">预览推送</button>
    </header>

    <section class="screen-admin">
      <div class="preview-frame">
        <div class="screen-preview">
          <div class="screen-top">
            <span>今日活动</span>
            <strong>老干部活动中心</strong>
          </div>
          <div class="screen-grid">
            <div>
              <b>3</b>
              <span>进行中</span>
            </div>
            <div>
              <b>126</b>
              <span>预约人次</span>
            </div>
            <div>
              <b>8</b>
              <span>开放场地</span>
            </div>
          </div>
        </div>
      </div>

      <aside class="publish-panel">
        <div class="status-row">
          <span class="live-dot" />
          <div>
            <strong>播放中</strong>
            <p>模板：今日活动摘要</p>
          </div>
        </div>
        <div class="history-list">
          <p>发布历史</p>
          <span>14:30 更新活动安排</span>
          <span>09:00 推送欢迎信息</span>
          <span>昨天 17:20 下线临时通知</span>
        </div>
      </aside>
    </section>
  </div>
</template>

<style scoped>
.bigscreen-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 24px;
}

.bigscreen-head p {
  margin: 0 0 8px;
  color: #0f766e;
  font-size: 13px;
  font-weight: 800;
}

.bigscreen-head h2 {
  margin: 0;
  font-size: 28px;
}

.bigscreen-head button {
  height: 38px;
  padding: 0 18px;
  border: none;
  border-radius: 19px;
  background: #111827;
  color: #fff;
  font-weight: 800;
}

.screen-admin {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 24px;
}

.preview-frame {
  border-radius: 28px;
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  padding: 28px;
}

.screen-preview {
  aspect-ratio: 16 / 9;
  border-radius: 22px;
  overflow: hidden;
  background:
    radial-gradient(circle at 82% 16%, rgba(34, 199, 184, .35), transparent 26%),
    linear-gradient(135deg, #0f172a, #111827 62%, #1f2937);
  color: #fff;
  padding: 34px;
  display: grid;
  align-content: space-between;
  box-shadow: 0 24px 64px rgba(15, 23, 42, .22);
}

.screen-top span {
  color: rgba(226, 232, 240, .72);
  font-size: 18px;
}

.screen-top strong {
  display: block;
  margin-top: 10px;
  font-size: 42px;
  letter-spacing: 0;
}

.screen-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}

.screen-grid div {
  border-radius: 18px;
  background: rgba(255, 255, 255, .1);
  border: 1px solid rgba(255, 255, 255, .14);
  padding: 18px;
}

.screen-grid b {
  display: block;
  font-size: 36px;
}

.screen-grid span {
  color: rgba(226, 232, 240, .76);
}

.publish-panel {
  border-radius: 24px;
  border: 1px solid #e2e8f0;
  background: rgba(255, 255, 255, .8);
  padding: 22px;
}

.status-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 28px;
}

.live-dot {
  width: 12px;
  height: 12px;
  border-radius: 999px;
  background: #22c7b8;
  box-shadow: 0 0 0 6px rgba(34, 199, 184, .14);
}

.status-row p,
.history-list p {
  margin: 4px 0 0;
  color: #64748b;
}

.history-list {
  display: grid;
  gap: 12px;
}

.history-list p {
  margin-bottom: 4px;
  font-weight: 800;
  color: #111827;
}

.history-list span {
  min-height: 40px;
  border-radius: 14px;
  background: #f8fafc;
  color: #475569;
  display: flex;
  align-items: center;
  padding: 0 12px;
}
</style>
