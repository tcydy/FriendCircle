<script setup>
import { useRouter } from 'vue-router'
import { ref, watch } from 'vue'
import request from '@/utils/request'
import { ElMessage } from 'element-plus'

const props = defineProps({
  post: {
    type: Object,
    default: () => ({})
  }
})

const router = useRouter()

// 本地维护点赞状态
const isLiked = ref(false)
const localLikesNum = ref(0)
const likeLoading = ref(false)
const imageError = ref(false) // 记录图片是否加载失败

// 监听传入的 post 数据
watch(() => props.post, (newPost) => {
  if (newPost) {
    localLikesNum.value = newPost.likesNum || 0
    imageError.value = false // 切换数据时重置图片状态

    if (typeof newPost.isLike === 'boolean') {
      isLiked.value = newPost.isLike
    } else {
      const userStr = localStorage.getItem('user')
      if (userStr && Array.isArray(newPost.likes)) {
        const currentUserId = JSON.parse(userStr).id
        isLiked.value = newPost.likes.includes(currentUserId)
      } else {
        isLiked.value = false
      }
    }
  }
}, { immediate: true, deep: true })

// 1. 跳转到帖子详情页
const goToDetail = () => {
  if (!props.post?.id) return
  router.push(`/front/post/${props.post.id}`)
}

// 2. 点击头像跳转到用户主页
const goToProfile = (e) => {
  e.stopPropagation()
  if (!props.post?.authorId) return
  router.push(`/front/profile/${props.post.authorId}`)
}

// 3. 点赞/取消点赞
const handleLike = async (e) => {
  e.stopPropagation()
  if (likeLoading.value || !props.post?.id) return

  likeLoading.value = true
  const action = isLiked.value ? 1 : 0

  try {
    const res = await request.post(`/posts/${props.post.id}/like`, action)

    if (res.code === 1) {
      isLiked.value = res.data.isLiked
      localLikesNum.value = res.data.likesNum
    }
  } catch (error) {
    console.error("点赞失败:", error)
    ElMessage.error("点赞失败，请稍后再试")
  } finally {
    likeLoading.value = false
  }
}
</script>

<template>
  <div class="post-card" v-if="post && post.id" @click="goToDetail">
    <!-- 0. 作者信息：左上角独立一行 -->
    <div class="card-header">
      <div class="author-info" @click="goToProfile">
        <el-avatar :src="post?.authorInfo?.avatar" :size="22" />
        <span class="nickname">{{ post?.authorInfo?.nickname || '用户' }}</span>
      </div>
    </div>

    <!-- 1. 文字区：在最上方铺满 -->
    <div class="card-body">
      <h3 class="card-title">{{ post?.title || '无标题动态' }}</h3>
      <p class="card-desc">{{ post?.content?.replace(/<[^>]+>/g, '').substring(0, 100) }}...</p>
    </div>

    <!-- 2. 图片区：在文字下方，左侧显示，尺寸缩小 -->
    <div class="card-cover" v-if="post?.images?.length && !imageError">
      <el-image
        :src="post.images[0]"
        fit="cover"
        class="cover-img"
        @click.stop="goToDetail"
        @error="imageError = true" 
      />
    </div>

    <!-- 3. 底部：仅点赞，靠右下角 -->
    <div class="card-footer">
      <div class="likes" @click="handleLike">
        <svg viewBox="0 0 1024 1024" width="16" height="16" style="transition: all 0.2s;">
          <path
            d="M512 901.2L448.4 845c-105.2-94.4-192.8-173-243.2-265.2C153.6 489.4 160 397.4 213.2 341.8c45.6-47.6 122.6-56 177.2-17.4l121.6 85 121.6-85c54.6-38.6 131.6-30.2 177.2 17.4 53.2 55.6 59.6 147.6 8 238-50.4 92.2-138 170.8-243.2 265.2L512 901.2z"
            :fill="isLiked ? '#e5484d' : 'none'"
            :stroke="isLiked ? '#e5484d' : '#98a2ab'"
            stroke-width="60"
            stroke-linejoin="round"
          />
        </svg>
        <span :class="{ 'is-liked-text': isLiked }">{{ localLikesNum }}</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* ==================== 设计变量（与学生管理页保持一致） ==================== */
.post-card {
  --primary: #00d15f;
  --primary-hover: #12e06f;
  --primary-soft: #e8fbf0;
  --primary-deep: #0b7a3e;
  --surface: #ffffff;
  --dark: #1a1d20;
  --body-text: #5c666e;
  --muted: #98a2ab;
  --danger: #e5484d;
  --line: #eef1f3;
  --radius-xl: 28px;
  --radius-pill: 999px;
  --shadow-soft: 0 12px 34px rgba(26, 29, 32, 0.05), 0 2px 8px rgba(26, 29, 32, 0.03);
  --shadow-hover: 0 18px 40px rgba(26, 29, 32, 0.09), 0 4px 12px rgba(26, 29, 32, 0.04);

  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-soft);
  color: var(--dark);
  cursor: pointer;
  transition: transform 0.25s ease, box-shadow 0.25s ease, border-color 0.25s ease;
  font-family: "Inter", "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", -apple-system, sans-serif;
  -webkit-font-smoothing: antialiased;
}

.post-card:hover {
  transform: translateY(-3px);
  border-color: transparent;
  box-shadow: var(--shadow-hover);
}

/* ================= 0. 作者信息（左上角独立一行） ================= */
.card-header {
  display: flex;
  align-items: center;
  padding: 18px 22px 0;
}

.author-info {
  display: flex;
  align-items: center;
  gap: 8px;
  overflow: hidden;
  cursor: pointer;
  transition: opacity 0.2s ease;
}

.author-info:hover {
  opacity: 0.75;
}

.author-info :deep(.el-avatar) {
  border: 1px solid #fff;
  box-shadow: 0 4px 10px rgba(26, 29, 32, 0.1);
  background: #f5f7f9;
}

.nickname {
  font-size: 13px;
  font-weight: 500;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 150px;
}

/* ================= 1. 文字区样式 ================= */
.card-body {
  padding: 12px 22px 12px;
}

.card-title {
  margin: 0 0 8px;
  font-size: 16px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--dark);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.5;
}

.card-desc {
  margin: 0;
  font-size: 14px;
  color: var(--body-text);
  line-height: 1.65;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* ================= 2. 图片区样式（下方小图） ================= */
.card-cover {
  /* 🌟 核心：不撑满宽度，限制最大宽高，靠左显示 */
  width: 160px; /* 图片最大宽度 */
  height: 120px; /* 图片固定高度，形成好看的 4:3 比例 */
  margin: 0 22px 16px; /* 左边距和文字对齐，下边距留白 */
  border-radius: 16px; /* 与整体大圆角风格呼应 */
  overflow: hidden;
  background-color: #f5f7f9;
  flex-shrink: 0;
}

.cover-img {
  width: 100%;
  height: 100%;
  display: block;
}

/* ================= 3. 底部信息样式（仅点赞，靠右） ================= */
.card-footer {
  padding: 12px 22px 16px;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  
  margin-top: auto; /* 如果卡片高度被拉伸，让底部始终在最下面 */
}

/* ================= 点赞区样式（药丸交互） ================= */
.likes {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-right: -8px;
  padding: 4px 10px;
  font-size: 13px;
  font-weight: 500;
  color: var(--muted);
  border-radius: var(--radius-pill);
  flex-shrink: 0;
  cursor: pointer;
  transition: background 0.2s ease, color 0.2s ease;
}

.likes:hover {
  background: var(--primary-soft);
  color: var(--primary-deep);
}

.likes:hover svg path {
  stroke: var(--primary);
  transition: all 0.2s;
}

.is-liked-text {
  color: var(--danger);
  font-weight: 700;
}

.likes:hover .is-liked-text {
  color: var(--danger);
}

.likes:hover svg path:not([fill="none"]) {
  stroke: var(--danger);
}
</style>