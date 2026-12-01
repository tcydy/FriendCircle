<script setup>

import { useRouter } from 'vue-router'
import { ref, watch, computed } from 'vue'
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

// 记录加载失败的图片索引
const failedImages = ref([])

// 当前可显示的图片（过滤掉加载失败的）
const visibleImages = computed(() =>
  (props.post?.images || []).filter((_, index) => !failedImages.value.includes(index))
)

// 监听传入的 post 数据
watch(() => props.post, (newPost) => {
  if (newPost) {
    localLikesNum.value = newPost.likesNum || 0
    failedImages.value = [] // 切换数据时重置失败图片记录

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

// 图片加载失败
const handleImageError = (index) => {
  if (!failedImages.value.includes(index)) {
    failedImages.value.push(index)
  }
}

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

    <!-- 1. 文字区 -->
    <div class="card-body">
      <h3 class="card-title">{{ post?.title || '无标题动态' }}</h3>
      <p class="card-desc">{{ post?.content?.replace(/<[^>]+>/g, '') }}</p>
    </div>

    <!-- 2. 图片区：有图片才显示；靠左排列，一行多图，高度固定，比例不变 -->
    <div class="card-cover" v-if="visibleImages.length">
      <el-image
        v-for="(img, index) in visibleImages"
        :key="index"
        :src="img"
        fit="cover"
        class="cover-img"
        @click.stop="goToDetail"
        @error="handleImageError(index)"
      />
    </div>

    <!-- 3. 底部：仅点赞，靠右下角 -->
    <div class="card-footer">
      <div class="likes" @click="handleLike">
        <svg viewBox="0 0 1024 1024" width="16" height="16" style="transition: all 0.2s;">
          <path
            d="M512 901.2L448.4 845c-105.2-94.4-192.8-173-243.2-265.2C153.6 489.4 160 397.4 213.2 341.8c45.6-47.6 122.6-56 177.2-17.4l121.6 85 121.6-85c54.6-38.6 131.6-30.2 177.2 17.4 53.2 55.6 59.6 147.6 8 238-50.4 92.2-138 170.8-243.2 265.2L512 901.2z"
            :fill="isLiked ? '#e5484d' : 'none'" :stroke="isLiked ? '#e5484d' : '#98a2ab'" stroke-width="60"
            stroke-linejoin="round" />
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

  height: 100%;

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
  line-clamp: 2;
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
  line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
  word-break: break-word;
}

/* ================= 2. 图片区样式（有图才渲染，靠左，一行多图，高度固定） ================= */
.card-cover {
  display: flex;
  align-items: flex-start;
  justify-content: flex-start;
  gap: 8px;
  margin: 0 22px 16px;
  padding: 0;
  overflow: hidden;   /* 超出卡片宽度的图片被裁掉，保证最多一行 */
  flex-shrink: 0;
}

.cover-img {
  height: 320px;      /* 固定高度 */
  width: auto;        /* 宽度按原图比例自动撑开 */
  display: block;
  border-radius: 16px;
  background-color: #f5f7f9;
  flex-shrink: 0;
  object-fit: cover;  /* 容器比例=图片比例，cover 不会裁剪 */
}

/* ================= 3. 底部信息样式（仅点赞，靠右） ================= */
.card-footer {
  padding: 12px 22px 16px;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  margin-top: auto;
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