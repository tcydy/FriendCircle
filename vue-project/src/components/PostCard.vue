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

    <!-- 3. 底部：作者和点赞 -->
    <div class="card-footer">
      <div class="author-info" @click="goToProfile">
        <el-avatar :src="post?.authorInfo?.avatar" :size="22" />
        <span class="nickname">{{ post?.authorInfo?.nickname || '匿名用户' }}</span>
      </div>

      <div class="likes" @click="handleLike">
        <svg viewBox="0 0 1024 1024" width="16" height="16" style="transition: all 0.2s;">
          <path
            d="M512 901.2L448.4 845c-105.2-94.4-192.8-173-243.2-265.2C153.6 489.4 160 397.4 213.2 341.8c45.6-47.6 122.6-56 177.2-17.4l121.6 85 121.6-85c54.6-38.6 131.6-30.2 177.2 17.4 53.2 55.6 59.6 147.6 8 238-50.4 92.2-138 170.8-243.2 265.2L512 901.2z"
            :fill="isLiked ? '#ff2442' : 'none'"
            :stroke="isLiked ? '#ff2442' : '#9ca3af'"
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
.post-card {
  background: #fff;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid #f1f2f6;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
  cursor: pointer;
  display: flex;
  flex-direction: column;
}

.post-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.06);
}

/* ================= 1. 文字区样式（最上方） ================= */
.card-body {
  padding: 16px 16px 10px;
}

.card-title {
  margin: 0 0 8px;
  font-size: 16px;
  font-weight: 600;
  color: #1a1a24;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.5;
}

.card-desc {
  margin: 0;
  font-size: 14px;
  color: #4b5563;
  line-height: 1.6;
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
  margin: 0 16px 12px; /* 左边距和文字对齐，下边距留白 */
  border-radius: 6px; /* 小圆角 */
  overflow: hidden;
  background-color: #f5f7fa;
  flex-shrink: 0;
}

.cover-img {
  width: 100%;
  height: 100%;
  display: block;
}

/* ================= 3. 底部信息样式 ================= */
.card-footer {
  padding: 10px 16px 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  border-top: 1px solid #f9fafb;
  margin-top: auto; /* 如果卡片高度被拉伸，让底部始终在最下面 */
}

.author-info {
  display: flex;
  align-items: center;
  gap: 6px;
  overflow: hidden;
  cursor: pointer;
  transition: opacity 0.2s;
}

.author-info:hover {
  opacity: 0.8;
}

.nickname {
  font-size: 13px;
  color: #9ca3af;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 150px;
}

/* ================= 点赞区样式 ================= */
.likes {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #9ca3af;
  flex-shrink: 0;
  cursor: pointer;
  transition: all 0.2s;
}

.likes:hover svg path {
  stroke: #00d03c;
  transition: all 0.2s;
}

.is-liked-text {
  color: #ff2442;
  font-weight: 600;
}
</style>