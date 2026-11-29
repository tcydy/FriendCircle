<script setup>
import { Location } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import { ref, watch } from 'vue' // 引入 watch 监听数据变化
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

// 🌟 监听传入的 post 数据，初始化点赞状态（解决刷新后点赞状态消失的问题）
watch(() => props.post, (newPost) => {
  if (newPost) {
    localLikesNum.value = newPost.likesNum || 0
    // 从 localStorage 获取当前登录用户
    const userStr = localStorage.getItem('user')
    if (userStr && newPost.likes) {
      const currentUserId = JSON.parse(userStr).id
      // 如果 likes 数组里包含当前用户 ID，说明已经点过赞
      isLiked.value = newPost.likes.includes(currentUserId)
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
  e.stopPropagation() // 阻止冒泡，防止触发进入详情页
  if (!props.post?.authorId) return
  router.push(`/front/profile/${props.post.authorId}`)
}

// 3. 点赞/取消点赞
const handleLike = async (e) => {
  e.stopPropagation() // 阻止冒泡
  if (likeLoading.value || !props.post?.id) return
  
  likeLoading.value = true
  // action: 0=点赞，1=取消点赞
  const action = isLiked.value ? 1 : 0
  
  try {
    // 🌟 根据文档，Body 直接传 action 数字（不加参数名）
    const res = await request.post(`/posts/${props.post.id}/like`, action)
    
    if (res.code === 1) {
      // 接口返回 data 里包含最新的点赞数和是否点赞状态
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
    <!-- 封面区域 -->
    <div class="card-cover">
      <el-image 
        v-if="post?.images?.length" 
        :src="post.images[0]" 
        fit="cover" 
        class="cover-img"
        lazy
        @click.stop="goToDetail" 
      />
      <div v-else class="no-image-placeholder">
        <span class="placeholder-text">暂无图片</span>
      </div>
    </div>

    <!-- 内容区 -->
    <div class="card-body">
      <h3 class="card-title">{{ post?.title || '无标题动态' }}</h3>
      <p class="card-desc">{{ post?.content?.replace(/<[^>]+>/g, '').substring(0, 40) }}...</p>
    </div>

    <!-- 底部 -->
    <div class="card-footer">
      <!-- 作者信息，点击跳转主页 -->
      <div class="author-info" @click="goToProfile">
        <el-avatar :src="post?.authorInfo?.avatar" :size="22" />
        <span class="nickname">{{ post?.authorInfo?.nickname || '匿名用户' }}</span>
      </div>
      
      <!-- 点赞按钮 -->
      <div class="likes" @click="handleLike">
        <!-- 原生 SVG 爱心，未点赞是空心，点赞后变实心红 -->
        <svg 
          viewBox="0 0 1024 1024" 
          width="16" 
          height="16" 
          style="transition: all 0.2s;"
        >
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
  height: 100%;
}

.post-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.06);
}

.card-cover {
  width: 100%;
  aspect-ratio: 3 / 4;
  background-color: #f5f7fa;
  position: relative;
}

.cover-img {
  width: 100%;
  height: 100%;
  display: block;
}

.no-image-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #fdfbfb 0%, #ebedee 100%);
}

.placeholder-text { 
  color: #b4b9c6; 
  font-size: 13px; 
}

.card-body { 
  padding: 12px 14px 8px; 
  flex: 1; 
}

.card-title {
  margin: 0 0 6px;
  font-size: 16px;
  font-weight: 600;
  color: #1a1a24;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.4;
}

.card-desc { 
  margin: 0; 
  font-size: 14px; 
  color: #6b7280; 
  white-space: nowrap; 
  overflow: hidden; 
  text-overflow: ellipsis; 
}

.card-footer {
  padding: 8px 14px 12px;
  display: flex;
  justify-content: space-between;
  align-items: center;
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
  max-width: 100px;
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

/* 鼠标悬浮时，灰色的空心圈变成主题绿 */
.likes:hover svg path {
  stroke: #00d03c;
  transition: all 0.2s;
}

/* 点赞后的文字颜色（红色） */
.is-liked-text {
  color: #ff2442;
  font-weight: 600;
}
</style>