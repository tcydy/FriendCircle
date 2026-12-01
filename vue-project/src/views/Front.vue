<script setup>
import { useRoute, useRouter } from "vue-router";
import { computed, ref, watch } from "vue";
import { ElMessage } from "element-plus";
import { projectName } from "../config/config.default.js";
import {
  Lock,
  SwitchButton,
  House,
  UserFilled,
  OfficeBuilding,
  User,
  Plus,
  Fold,
  Expand,
  Search
} from "@element-plus/icons-vue";

const router = useRouter();
const route = useRoute();

// 搜索
const searchKeyword = ref('');
const handleSearch = () => {
  if (!searchKeyword.value.trim()) return;
  router.push({ path: '/front/search', query: { keyword: searchKeyword.value } });
};

// 用户
function getUser() {
  try {
    const str = localStorage.getItem("user");
    return str ? JSON.parse(str) : {};
  } catch {
    return {};
  }
}
const user = ref(getUser());

// 侧边栏折叠
const isCollapse = ref(localStorage.getItem("isCollapse") === "1");
const sideWidth = computed(() => (isCollapse.value ? 64 : 200));
const logoTextShow = computed(() => !isCollapse.value);

const toggleCollapse = (val) => {
  isCollapse.value = val;
  localStorage.setItem("isCollapse", val ? "1" : "0");
};

// 退出
const logout = () => {
  localStorage.removeItem("user");
  ElMessage.success("退出成功");
  router.replace("/login");
};

// 更新用户
const handleUpdateUser = (updatedUser) => {
  user.value = updatedUser;
  localStorage.setItem("user", JSON.stringify(updatedUser));
  ElMessage.success("更新成功");
};
const handleUpdateUserFail = () => {
  ElMessage.error("更新失败");
};

const defaultAvatar = "https://cube.elemecdn.com/3/7c/3ea6beec64369c2642b92c6726f1epng.png";

/* ==================== 左侧 Tabs 导航 ==================== */
const menus = [
  { path: "/front/square",    title: "首页", icon: House },
  { path: "/front/following", title: "关注", icon: UserFilled },
  { path: "/front/nearby",    title: "附近", icon: OfficeBuilding },
  { path: "/front/profile",   title: "我的", icon: User },
  { path: "/front/publish",   title: "发布", icon: Plus },
];

const activeTab = ref(route.path);

// 路由变化 → 同步激活的 tab
watch(
  () => route.path,
  (path) => {
    activeTab.value = path;
  }
);

// 点击 tab → 跳转路由
const handleTabChange = (name) => {
  if (name !== route.path) {
    router.push(name);
  }
};
</script>

<template>
  <div class="admin-layout">
    <!-- 顶部导航 -->
    <header class="admin-header">
      <div class="header-left">
        <div class="logo-container">
          <router-link to="/front/square" class="dropdown-link">
            <h1 class="logo-text">
              {{ projectName }}
            </h1>
          </router-link>
        </div>
      </div>

      <div class="header-center">
        <el-input
          v-model="searchKeyword"
          placeholder="搜索动态标题..."
          :prefix-icon="Search"
          @keyup.enter="handleSearch"
          clearable
          class="top-search"
        />
      </div>

      <div class="header-right">
        <el-dropdown>
          <div class="user-info">
            <div class="user-avatar">
              <img :src="user.avatar || defaultAvatar" alt="avatar" />
            </div>
            <span class="user-name">
              {{ user.nickname || user.username || "用户" }}
            </span>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item>
                <router-link to="/front/person" class="dropdown-link">
                  <el-icon><User /></el-icon>
                  <span>个人信息</span>
                </router-link>
              </el-dropdown-item>
              <el-dropdown-item>
                <router-link to="/front/password" class="dropdown-link">
                  <el-icon><Lock /></el-icon>
                  <span>修改密码</span>
                </router-link>
              </el-dropdown-item>
              <el-dropdown-item>
                <div @click="logout" class="dropdown-link">
                  <el-icon><SwitchButton /></el-icon>
                  <span>退出登录</span>
                </div>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <!-- 主体：左侧 tabs（固定收起） + 右侧内容 -->
    <div class="admin-container">
      <el-tabs
        v-model="activeTab"
        tab-position="left"
        class="admin-sidebar admin-tabs is-collapse"
        @tab-change="handleTabChange"
      >
        <el-tab-pane
          v-for="item in menus"
          :key="item.path"
          :name="item.path"
        >
          <template #label>
            <el-tooltip
              :content="item.title"
              placement="right"
              effect="light"
              :show-after="200"
            >
              <div class="tab-label">
                <el-icon :size="18">
                  <component :is="item.icon" />
                </el-icon>
              </div>
            </el-tooltip>
          </template>
        </el-tab-pane>
      </el-tabs>

      <main class="admin-content">
        <router-view @update-user="handleUpdateUser" @update-user-fail="handleUpdateUserFail" />
      </main>
    </div>
  </div>
</template>

<style lang="scss" scoped>
/* ==================== 设计令牌 ==================== */
.admin-layout {
  --font-color-primary: #00d639;
  --front-color-primary: rgba(0, 214, 57, 0.12);

  --c-bg: #f5f6fa;
  --c-surface: #ffffff;
  --c-text: #1e1f2b;
  --c-text-sub: #8b90a0;
  --c-border: #eceef4;
  --radius-card: 20px;
  --shadow-card: 0 10px 30px rgba(0, 0, 0, 0.03), 0 24px 60px rgba(17, 24, 39, 0.04);

  display: flex;
  flex-direction: column;
  height: 100vh;
  overflow: hidden;
  background-color: var(--c-bg);
  font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Microsoft YaHei', sans-serif;
  -webkit-font-smoothing: antialiased;
}

/* ==================== 顶部导航 ==================== */
.admin-header {
  height: 60px;
  background-color: var(--c-surface);
  color: var(--c-text);
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.02);
  border-bottom: 1px solid var(--c-border);
  z-index: 1000;

  .header-left {
    display: flex;
    align-items: center;
    padding: 0 10px;

    .logo-container {
      height: 60px;
      display: flex;
      align-items: center;
      justify-content: center;
      overflow: hidden;
      cursor: pointer;

      .logo-text {
        padding: 10px;
        font-size: 18px;
        font-weight: 700;
        color: var(--c-text);
        margin: 0;
        white-space: nowrap;
      }
    }
  }

  .header-right {
    display: flex;
    align-items: center;
    margin-right: 20px;

    .user-info {
      display: flex;
      align-items: center;
      cursor: pointer;
      padding: 6px 12px;
      border-radius: 12px;
      transition: background 0.2s;

      &:hover {
        background-color: var(--c-bg);
      }

      .user-avatar {
        width: 32px;
        height: 32px;
        border-radius: 50%;
        overflow: hidden;
        margin-right: 8px;
        background-color: var(--c-bg);
        border: 1px solid var(--c-border);

        img {
          width: 100%;
          height: 100%;
          object-fit: cover;
          outline: none !important;
        }
      }

      .user-name {
        font-size: 14px;
        color: var(--c-text);
        font-weight: 500;
      }
    }
  }
}

/* ==================== 主体容器 ==================== */
.admin-container {
  display: flex;
  flex: 1;
  min-height: 0;
  overflow: hidden;
  gap: 20px;
  padding: 20px;
  background-color: var(--c-bg);
}

/* ==================== 左侧 Tabs 卡片 ==================== */
.admin-sidebar {
  height: fit-content;
  align-self: center;
  width: 64px;              /* 固定收起宽度 */
  background: var(--c-surface);
  border-radius: var(--radius-card);
  overflow: hidden;
  padding: 12px 8px;
  flex-shrink: 0;

  :deep(.el-tabs) {
    height: auto;
    overflow: hidden;
  }

  :deep(.el-tabs__header) {
    width: 100%;
    float: none;
    margin: 0;
    border-right: none;
  }

  :deep(.el-tabs__nav-wrap) {
    width: 100%;
  }

  :deep(.el-tabs__nav-wrap::after) {
    display: none;
  }

  :deep(.el-tabs__nav) {
    width: 100%;
    height: auto;
    border: none;
  }

  :deep(.el-tabs__active-bar) {
    display: none;
  }

  :deep(.el-tabs__content) {
    display: none;
  }

  /* 菜单项：仅图标居中 */
  :deep(.el-tabs__item) {
    display: flex;
    align-items: center;
    justify-content: center;
    width: 100%;
    height: 48px;
    line-height: 48px;
    padding: 0 !important;
    margin-bottom: 6px;
    border-radius: 10px;
    color: var(--c-text-sub);
    text-align: center;
    transition: all 0.2s ease;

    &:last-child {
      margin-bottom: 0;
    }

    &:hover {
      color: var(--c-text);
      background: var(--c-bg);
    }

    &.is-active {
      background: var(--front-color-primary);
      color: var(--font-color-primary);
      font-weight: 600;

      .el-icon {
        color: var(--font-color-primary);
      }
    }
  }
}

.tab-label {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  white-space: nowrap;
}

/* ==================== 右侧内容区 ==================== */
.admin-content {
  flex: 1;
  overflow: auto;

}

/* ==================== 下拉菜单链接 ==================== */
.dropdown-link {
  display: flex;
  align-items: center;
  color: var(--c-text);
  text-decoration: none;
  padding: 4px 0;

  .el-icon {
    margin-right: 8px;
    font-size: 16px;
    color: var(--c-text-sub);
  }

  &:hover {
    color: var(--font-color-primary);

    .el-icon {
      color: var(--font-color-primary);
    }
  }
}
</style>

<style scoped>
/* ==================== 顶部搜索框 ==================== */
.header-center {
  flex: 1;
  display: flex;
  justify-content: center;
  padding: 0 20px;
}
.top-search {
  max-width: 400px;
}
:deep(.top-search .el-input__wrapper) {
  border-radius: 9999px;
  background-color: #f5f7fa;
  box-shadow: none;
}
:deep(.top-search .el-input__wrapper.is-focus) {
  background-color: #fff;
  box-shadow: 0 0 0 1px #00d03c inset;
}

:deep(.el-dropdown *) {
  outline: none !important;
}

/* 悬停提示：浅色圆角风格 */
:deep(.el-popper.is-light) {
  border-radius: 10px !important;
  border: 1px solid var(--c-border) !important;
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.06) !important;
}
</style>


