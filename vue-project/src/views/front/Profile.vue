<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { UserRound } from 'lucide-vue-next'
import PostCard from '@/components/PostCard.vue'
import request from '@/utils/request.js'

const route = useRoute()
const viewerId = JSON.parse(localStorage.getItem('user') || '{}')?.id
const userId = computed(() => route.params.userId)
const isOwnProfile = computed(() => userId.value === viewerId)
const profile = ref(null)
const profileLoading = ref(false)
const profileError = ref(false)
const posts = ref([])
const postsLoading = ref(false)
const postsError = ref(false)
const hasMore = ref(true)
const updatingFollow = ref(false)
const pageSize = 10
let profileVersion = 0

async function loadProfile(id, version) {
  profileLoading.value = true
  profileError.value = false
  try {
    const { data } = await request.get(`/users/${encodeURIComponent(id)}`)
    if (version === profileVersion) profile.value = data
  } catch {
    if (version === profileVersion) profileError.value = true
  } finally {
    if (version === profileVersion) profileLoading.value = false
  }
}

async function loadPosts(id, version) {
  if (postsLoading.value || !hasMore.value) return
  postsLoading.value = true
  postsError.value = false
  const cursor = posts.value.at(-1)?.createdAt
  try {
    const { data } = await request.get(`/posts/myPost/${encodeURIComponent(id)}`, {
      params: { size: pageSize, lastCreatedAt: cursor }
    })
    if (version !== profileVersion) return
    posts.value.push(...data)
    const nextCursor = data.at(-1)?.createdAt
    hasMore.value = data.length === pageSize && Boolean(nextCursor) && nextCursor !== cursor
  } catch {
    if (version === profileVersion) postsError.value = true
  } finally {
    if (version === profileVersion) postsLoading.value = false
  }
}

function reloadPosts() {
  posts.value = []
  postsLoading.value = false
  hasMore.value = true
  loadPosts(userId.value, profileVersion)
}

async function toggleFollow() {
  if (updatingFollow.value || !profile.value || isOwnProfile.value) return
  const target = profile.value
  const previousState = Boolean(target.isFollowing)
  const version = profileVersion
  updatingFollow.value = true
  try {
    const { data } = await request.post(`/users/follow/${encodeURIComponent(target.id)}`, previousState ? 1 : 0)
    if (version !== profileVersion) {
      if (userId.value === target.id) {
        profileVersion += 1
        loadProfile(target.id, profileVersion)
        reloadPosts()
      }
      return
    }
    target.isFollowing = data
    if (data !== previousState) {
      const stats = target.stats ??= {}
      stats.followerCount = Math.max(0, (stats.followerCount ?? 0) + (data ? 1 : -1))
      // 关注关系也会影响后端返回的可见动态。
      profileVersion += 1
      reloadPosts()
    }
  } catch {
    // 公共请求封装已显示失败原因。
  } finally {
    updatingFollow.value = false
  }
}

watch(userId, (id) => {
  profileVersion += 1
  profile.value = null
  loadProfile(id, profileVersion)
  reloadPosts()
}, { immediate: true })
</script>

<template>
  <div class="profile-page">
    <p v-if="profileLoading" class="status" role="status">正在加载个人资料…</p>
    <div v-else-if="profileError" class="status">
      个人资料加载失败
      <el-button round @click="loadProfile(userId, profileVersion)">重试</el-button>
    </div>
    <p v-else-if="!profile" class="status">该用户不存在</p>
    <template v-else>
      <header class="profile-card">
        <div class="profile-heading">
          <el-avatar :size="72" :src="profile.avatar" class="profile-avatar">
            <UserRound :size="32" />
          </el-avatar>
          <div class="profile-details">
            <h1>{{ profile.nickname || profile.username || '用户' }}</h1>
            <p>{{ profile.profile || '暂无简介' }}</p>
          </div>
          <RouterLink v-if="isOwnProfile" :to="{ name: 'FrontPerson' }" class="action">
            编辑资料
          </RouterLink>
          <el-button v-else round class="action" :class="{ active: !profile.isFollowing }"
            :loading="updatingFollow" @click="toggleFollow">
            {{ profile.isFollowing ? '取消关注' : '关注' }}
          </el-button>
        </div>
        <div class="stats">
          <RouterLink v-if="isOwnProfile" :to="{ name: 'FrontRelations', query: { type: '0' } }">
            <strong>{{ profile.stats?.followingCount ?? 0 }}</strong> 关注
          </RouterLink>
          <span v-else><strong>{{ profile.stats?.followingCount ?? 0 }}</strong> 关注</span>
          <RouterLink v-if="isOwnProfile" :to="{ name: 'FrontRelations', query: { type: '1' } }">
            <strong>{{ profile.stats?.followerCount ?? 0 }}</strong> 粉丝
          </RouterLink>
          <span v-else><strong>{{ profile.stats?.followerCount ?? 0 }}</strong> 粉丝</span>
        </div>
      </header>

      <section aria-labelledby="posts-heading">
        <h2 id="posts-heading">动态</h2>
        <div class="posts">
          <PostCard v-for="post in posts" :key="post.id" :post="post" />
        </div>
        <p v-if="!postsLoading && !postsError && !posts.length" class="status">暂无可见动态</p>
        <div v-if="hasMore || postsError" class="status">
          <span v-if="postsError">动态加载失败</span>
          <el-button v-if="posts.length || postsError || postsLoading" round
            :loading="postsLoading" @click="loadPosts(userId, profileVersion)">
            {{ postsError ? '重试' : postsLoading ? '加载中' : '加载更多' }}
          </el-button>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.profile-page {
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
.profile-card {
  padding: 24px;
  border: 1px solid var(--border);
  border-radius: 24px;
  background: #fff;
}
.profile-heading { display: flex; align-items: center; flex-wrap: wrap; gap: 16px; }
.profile-avatar { flex-shrink: 0; background: var(--green-soft); color: #15753c; }
.profile-details { flex: 1 1 160px; min-width: 0; overflow-wrap: anywhere; }
h1 { margin: 0; font-size: 22px; }
p { margin: 4px 0 0; color: #646e7c; }
.action {
  display: inline-flex;
  align-items: center;
  padding: 0 18px;
  height: 36px;
  border: 1px solid var(--border);
  border-radius: 999px;
  background: #fff;
  color: #303943;
  font-weight: 600;
  text-decoration: none;
}
.action.active { background: var(--green); border-color: var(--green); color: #12321e; }
.action:hover { background: var(--green-soft); border-color: var(--green); }
.stats { display: flex; gap: 22px; margin-top: 20px; color: #646e7c; }
.stats a { color: inherit; text-decoration: none; }
.stats a:hover { color: #15753c; }
.stats strong { color: #1a1a24; }
h2 { margin: 28px 0 14px; font-size: 18px; }
.posts { display: grid; gap: 16px; }
.status { padding: 20px 0; text-align: center; color: #646e7c; }
.status span { margin-right: 8px; }
</style>
