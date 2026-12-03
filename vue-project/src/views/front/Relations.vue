<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Search, UserRound, UsersRound } from 'lucide-vue-next'
import request from '@/utils/request.js'

const route = useRoute()
const listType = computed(() => route.query.type === '1' ? 1 : 0)
const keyword = ref('')
const rows = ref([])
const loading = ref(false)
const loadError = ref(false)
const pendingIds = ref(new Set())
const pageSize = 50
const reachedLimit = ref(false)
let listVersion = 0

async function loadFollowStatus(row, version) {
  row.statusError = false
  try {
    const { data } = await request.get(`/users/${encodeURIComponent(row.id)}`)
    if (version === listVersion) {
      row.isFollowing = typeof data?.isFollowing === 'boolean' ? data.isFollowing : null
      row.statusError = row.isFollowing === null
    }
  } catch {
    if (version === listVersion) row.statusError = true
  }
}

async function loadRelations(type, search, version) {
  try {
    const { data } = await request.get('/users/relations', {
      params: { type, keyword: search, size: pageSize }
    })
    if (version !== listVersion) return
    rows.value = data.map(user => ({
      ...user,
      isFollowing: type === 0 ? true : user.isFollowing ?? null,
      statusError: false
    }))
    reachedLimit.value = data.length === pageSize
    loading.value = false

    // 粉丝不一定被我关注，列表接口未提供该状态时回查用户信息。
    const unchecked = rows.value.filter(row => row.isFollowing === null)
    for (let i = 0; i < unchecked.length && version === listVersion; i += 5) {
      await Promise.all(unchecked.slice(i, i + 5).map(row => loadFollowStatus(row, version)))
    }
  } catch {
    if (version === listVersion) {
      loadError.value = true
      loading.value = false
    }
  }
}

function resetList() {
  listVersion += 1
  loading.value = true
  loadError.value = false
  rows.value = []
  reachedLimit.value = false
  return listVersion
}

function refreshList() {
  loadRelations(listType.value, keyword.value.trim(), resetList())
}

async function toggleFollow(row) {
  if (row.isFollowing === null || pendingIds.value.has(row.id)) return
  const version = listVersion
  pendingIds.value.add(row.id)
  try {
    const { data } = await request.post(`/users/follow/${encodeURIComponent(row.id)}`, row.isFollowing ? 1 : 0)
    if (listType.value === 0 || version !== listVersion) {
      refreshList()
    } else {
      row.isFollowing = data
    }
  } catch {
    // 公共请求封装已显示失败原因。
  } finally {
    pendingIds.value.delete(row.id)
  }
}

watch([listType, () => keyword.value.trim()], ([type, search], previous, onCleanup) => {
  const version = resetList()
  const delay = previous[0] === type ? 250 : 0
  const timer = setTimeout(() => loadRelations(type, search, version), delay)
  onCleanup(() => {
    clearTimeout(timer)
    listVersion += 1
  })
}, { immediate: true })
</script>

<template>
  <div class="relations-page">
    <header class="page-heading">
      <div class="heading-icon"><UsersRound :size="22" /></div>
      <h1>关注与粉丝</h1>
    </header>

    <nav class="list-switch" aria-label="关系列表">
      <RouterLink v-for="(label, type) in ['我的关注', '我的粉丝']" :key="type"
        :to="{ name: 'FrontRelations', query: { type: String(type) } }"
        :class="{ selected: listType === type }" :aria-current="listType === type ? 'page' : undefined">
        {{ label }}
      </RouterLink>
    </nav>
    <el-input v-model="keyword" clearable :prefix-icon="Search" class="search"
      aria-label="按昵称搜索" :placeholder="listType === 0 ? '搜索我关注的人' : '搜索我的粉丝'" />

    <p v-if="loading" class="status" role="status">正在加载列表…</p>
    <div v-else-if="loadError" class="status">
      列表加载失败
      <el-button round @click="refreshList">重试</el-button>
    </div>
    <p v-else-if="!rows.length" class="status">
      {{ keyword.trim() ? '没有匹配的昵称' : listType === 0 ? '你还没有关注任何人' : '你还没有粉丝' }}
    </p>
    <template v-else>
      <ul class="relation-list">
        <li v-for="row in rows" :key="row.id" class="relation-row">
          <RouterLink :to="{ name: 'FrontProfile', params: { userId: row.id } }" class="user-link">
            <el-avatar :src="row.avatar" :size="48" class="avatar"><UserRound :size="22" /></el-avatar>
            <div class="user-info">
              <strong>{{ row.nickname || '用户' }}</strong>
              <p>{{ row.profile || '暂无简介' }}</p>
            </div>
          </RouterLink>
          <el-button v-if="row.statusError" round class="follow-button"
            @click="loadFollowStatus(row, listVersion)">重试状态</el-button>
          <el-button v-else round class="follow-button" :class="{ active: row.isFollowing === false }"
            :loading="pendingIds.has(row.id) || row.isFollowing === null" @click="toggleFollow(row)">
            {{ row.isFollowing === null ? '查询中' : row.isFollowing ? '取消关注' : '关注' }}
          </el-button>
        </li>
      </ul>
      <p v-if="reachedLimit" class="status">当前最多显示 {{ pageSize }} 条，可按昵称缩小范围。</p>
    </template>
  </div>
</template>

<style scoped>
.relations-page {
  --green: #00d03c;
  --green-soft: #e7f9ee;
  --border: #eceef4;
  width: 100%;
  max-width: 800px;
  margin: 0 auto;
  padding: clamp(16px, 4vw, 40px);
  box-sizing: border-box;
  color: #1a1a24;
}
.page-heading { display: flex; align-items: center; gap: 16px; margin-bottom: 24px; }
.heading-icon {
  display: grid;
  place-items: center;
  width: 48px;
  height: 48px;
  border-radius: 16px;
  background: var(--green-soft);
  color: #15753c;
}
h1 { margin: 0; font-size: 22px; }
.list-switch { display: flex; gap: 8px; margin-bottom: 16px; }
.list-switch a {
  padding: 8px 16px;
  border-radius: 999px;
  color: #646e7c;
  text-decoration: none;
}
.list-switch a.selected { background: var(--green-soft); color: #146d36; font-weight: 600; }
.search :deep(.el-input__wrapper) {
  min-height: 44px;
  padding: 0 14px;
  border-radius: 16px;
  background: #f7f8fa;
}
.search :deep(.el-input__wrapper.is-focus) { box-shadow: 0 0 0 1px var(--green) inset; }
.relation-list {
  margin: 20px 0 0;
  padding: 0;
  list-style: none;
  border: 1px solid var(--border);
  border-radius: 24px;
}
.relation-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 16px;
}
.relation-row + .relation-row { border-top: 1px solid var(--border); }
.user-link { display: flex; align-items: center; gap: 12px; min-width: 0; color: inherit; text-decoration: none; }
.user-link:hover strong { color: #15753c; }
.avatar { flex-shrink: 0; background: var(--green-soft); color: #15753c; }
.user-info { min-width: 0; overflow-wrap: anywhere; }
.user-info p { margin: 3px 0 0; color: #646e7c; font-size: 14px; }
.follow-button { flex-shrink: 0; }
.follow-button.active { background: var(--green); border-color: var(--green); color: #12321e; }
.follow-button:hover { background: var(--green-soft); border-color: var(--green); color: #146d36; }
.status { padding: 20px 0; text-align: center; color: #646e7c; }
</style>
