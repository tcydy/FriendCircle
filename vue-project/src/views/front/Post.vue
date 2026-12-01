<script setup>
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Delete, ChatDotRound, Location } from '@element-plus/icons-vue'
import request from '@/utils/request'


const route = useRoute();
const router = useRouter();

const postId = ref(route.params.postId || '');

const currentUser = (() => {
  try {
    return JSON.parse(localStorage.getItem('user') || '{}') || {}
  } catch (e) {
    return {}
  }

})()

//--------状态----------
const post = ref(null)
const loading = ref(false)
const failed = ref(false)
const errorMsg = ref('')

const isLiked = ref(false)
const likesNum = ref(0)
const likeLoading = ref(false)

const commentText = ref('')
const commentLoading = ref(false)

//--------计算属性-------
const isAuthor = computed(() => !!post.value && post.value.authorId === currentUser.id)
const comments = computed(() => post.value?.comments || [])
const images = computed(() => post.value?.images || [])

const haveImages = computed(() => {
  if (!images||images.length===0)
    return false;
  if (images[0] === null || images[0] === '' || images[0] === ' ')
    return false;
  return true;
}
)

//1张大图、2张2列、3张以上3列
const imageCols = computed(() => Math.min(images.value.length || 1, 3))

//可见范围：0=公开、1=私密（仅自己可见）、2=仅被关注可见
const statusText = computed(() => {
  const map = {
    0: '公开',
    1: '仅自己可见',
    2: '仅被关注可见'
  }
  return map[post.value?.status] ?? '公开'
})

const locationText = computed(() => {
  const loc = post.value?.location
  if (!loc) return ''
  if (loc.name) return loc.name
  const c = loc.geo?.coordinates
  if (Array.isArray(c) && c.length === 2) {
    return `${Number(c[1]).toFixed(4)}, ${Number(c[0]).toFixed(4)}`

  }
  return ''
})

//后端返回 "2026-11-27 23:38:35"（不带时区，按本地时间解析）
const formatTime = (val) => {
  if (!val) return ''
  const d = new Date(String(val).replace(' ', 'T'))
  if (Number.isNaN(d.getTime())) return String(val)

  const diff = Date.now() - d.getTime()
  const MIN = 60 * 1000
  const HOUR = 60 * MIN
  const DAY = 24 * HOUR

  if (diff < MIN) return '刚刚'
  if (diff < HOUR) return `${Math.floor(diff / MIN)}分钟前`
  if (diff < DAY) return `${Math.floor(diff / HOUR)}小时前`
  if (diff < DAY * 5) return `${Math.floor(diff / DAY)}天前`


  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

//富文本入库的是HTML，v-html渲染前先做一次安全清洗
const sanitizeHtml = (html) => {
  if (!html) return ''
  const doc = new DOMParser().parseFromString(`<div>${html}</div>`, 'text/html')
  const root = doc.body.firstElementChild
  if (!root) return ''

  root.querySelectorAll('script,iframe,object,embed,style,link,meta').forEach((el) => el.remove())

  root.querySelectorAll('*').forEach((el) => {
    Array.from(el.attributes).forEach((attr) => {
      const name = attr.name.toLowerCase()
      const value = (attr.value || '').trim().toLowerCase()
      if (name.startsWith('on')) {
        el.removeAttribute(attr.name)
      } else if ((name === 'href' || name === 'src') && value.startsWith('javascript:')) {
        el.removeAttribute(attr.name)
      }
    })
  })

  return root.innerHTML

}

const safeContent = computed(() => sanitizeHtml(post.value?.content))

//1. 加载详情
const fetchDetail = async () => {
  if (!postId.value) {
    failed.value = true
    errorMsg.value = '缺少动态id，地址不正确'
    return
  }

  loading.value = true
  failed.value = false
  errorMsg.value = ''

  try {
    const res = await request.get(`/posts/${postId.value}`)
    const data = res.data

    if (!data || !data.id) {
      failed.value = true
      errorMsg.value = '动态不存在或没有访问权限'
      return
    }

    post.value = data
    isLiked.value = !!data.isLiked
    likesNum.value = Number(data.likesNum) || 0
  } catch (e) {
    //没权限/已删除/后端异常
    console.warn('加载详情失败：', e)
    failed.value = true
    errorMsg.value = '动态不存在、已被删除或没有访问权限'
  }
  finally {
    loading.value = false
  }
}


//2. 点赞/取消点赞
const toggleLike = async () => {
  if (likeLoading.value || !post.value) return
  likeLoading.value = true

  try {
    //后端 @RequestBody Integer action：0=点赞  1=取消（必须是裸数字）
    const action = isLiked.value ? 1 : 0
    const res = await request.post(`/posts/${postId.value}/like`, action)

    if (res.code === 1 && res.data) {
      isLiked.value = !!res.data.isLiked
      likesNum.value = res.data.likesNum ?? likesNum.value
    }
  } catch (e) {
    console.warn('点赞失败：', e)

  } finally {
    likeLoading.value = false
  }
}

//3. 发表评论
const submitComment = async () => {
  const content = commentText.value.trim()
  if (!content) {
    ElMessage.warning('评论内容不能为空')
    return
  }
  if (content.length > 200) {
    ElMessage.warning('评论内容不能超过200字')
    return
  }
  if (commentLoading.value) return

  commentLoading.value = true
  try {
    const res = await request.post(
      `/posts/${postId.value}/comment`,
      content, // 直接传裸字符串，不要包成 { content }
      {
        headers: { 'Content-Type': 'text/plain;charset=utf-8' },
        // 关键：让 axios 原样发送字符串，不做 JSON.stringify
        transformRequest: [(data) => data],
      }
    )

    if (res.code === 1 && res.data) {
      if (!post.value.comments) post.value.comments = []
      post.value.comments.push(res.data)
      commentText.value = ''
      ElMessage.success('评论成功')
    } else {
      ElMessage.error(res.msg || '评论失败')
    }
  } catch (e) {
    console.warn('发表评论失败：', e)
    ElMessage.error('评论失败，请稍后重试')
  } finally {
    commentLoading.value = false
  }
}

//4. 删除评论
//后端权限：帖子作者或评论作者本人
const canDeleteComment = (item) => {
  return isAuthor.value || item.userId === currentUser.id
}

const removeComment = async (item) => {
  try {
    await ElMessageBox.confirm('确认删除该评论吗？', '提示', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    await request.delete(`/posts/${postId.value}/comment/${item.id}`)
    post.value.comments = (post.value.comments || []).filter((c) => c.id !== item.id)
    ElMessage.success('评论已删除')
  } catch (e) {
    console.warn('删除评论失败：', e)

  }
}

//5. 删除动态
const removePost = async () => {
  try {
    await ElMessageBox.confirm('确认删除该动态吗？', '提示', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await request.post(`/posts/delete/${postId.value}`)
    ElMessage.success('动态已删除')
    router.replace('/front/square')
  } catch (e) {
    console.warn('删除动态失败：', e)

  }

}

//---------导航-------
const goBack = () => {
  if (window.history.length > 1) {
    router.back()
  } else {
    router.replace('/front/square')
  }
}

const goProfile = () => {
  if (post.value?.authorId) {
    router.push(`/front/profile/${post.value.authorId}`)
  }
}

//--------初始化&地址变化--------
onMounted(fetchDetail)
//在详情页再点进另一条动态时，地址变了但组件不会重建，要重新请求
watch(
  () => route.params.postId,
  (val) => {
    if (val && val !== postId.value) {
      postId.value = val
      post.value = null
      commentText.value = ''
      fetchDetail()
    }
  }
)


</script>
<template>
  <div class="detail-page">

    <!-- ==================== 顶部返回 ==================== -->
    <div class="page-toolbar">
      <el-button text :icon="ArrowLeft" @click="goBack">返回</el-button>
    </div>

    <!-- ==================== 加载中 ==================== -->
    <div v-if="loading" class="detail-card">
      <el-skeleton :rows="6" animated />
    </div>

    <!-- ==================== 失败 / 无权限 ==================== -->
    <div v-else-if="failed" class="detail-card state-card">
      <el-empty :description="errorMsg">
        <el-button type="primary" round color="#00d03c" @click="fetchDetail">重新加载</el-button>
        <el-button round @click="router.push('/front/square')">回广场</el-button>
      </el-empty>
    </div>

    <!-- ==================== 正文 ==================== -->
    <template v-else-if="post">

      <article class="detail-card">
        <!-- 作者信息 -->
        <header class="post-header">
          <div class="author" @click="goProfile">
            <el-avatar :src="post.authorInfo?.avatar" :size="44">
              {{ (post.authorInfo?.nickname || '匿')[0] }}
            </el-avatar>
            <div class="author-meta">
              <span class="author-name">{{ post.authorInfo?.nickname || '匿名用户' }}</span>
              <span class="post-time">
                {{ formatTime(post.createdAt) }}
                <el-tag v-if="isAuthor" size="small" effect="plain" class="status-tag">{{ statusText }}</el-tag>
              </span>
            </div>
          </div>

          <el-button v-if="isAuthor" type="danger" plain round size="small" :icon="Delete" @click="removePost">
            删除动态
          </el-button>
        </header>

        <!-- 标题 -->
        <h1 class="post-title">{{ post.title || '无标题动态' }}</h1>

        <!-- 富文本正文（已做 XSS 清洗） -->
        <div class="post-content" v-html="safeContent"></div>

        <!-- 图片 -->
        <div v-if="haveImages" class="post-images" :class="`cols-${imageCols}`">
          <el-image v-for="(img, index) in images" :key="img + index" :src="img" fit="cover" class="post-image"
            :preview-src-list="images" :initial-index="index" preview-teleported lazy />
        </div>

        <!-- 位置 -->
        <div v-if="locationText" class="post-location">
          <el-icon>
            <Location />
          </el-icon>
          <span>{{ locationText }}</span>
        </div>

        <!-- 操作条 -->
        <footer class="post-actions">
          <div class="action-info">
            <el-icon>
              <ChatDotRound />
            </el-icon>
            <span>{{ comments.length }}</span>
          </div>
          <button class="action-btn" :class="{ 'is-liked': isLiked }" :disabled="likeLoading" @click="toggleLike">
            <svg viewBox="0 0 1024 1024" width="18" height="18">
              <path
                d="M512 901.2L448.4 845c-105.2-94.4-192.8-173-243.2-265.2C153.6 489.4 160 397.4 213.2 341.8c45.6-47.6 122.6-56 177.2-17.4l121.6 85 121.6-85c54.6-38.6 131.6-30.2 177.2 17.4 53.2 55.6 59.6 147.6 8 238-50.4 92.2-138 170.8-243.2 265.2L512 901.2z"
                :fill="isLiked ? '#ff2442' : 'none'" :stroke="isLiked ? '#ff2442' : '#9ca3af'" stroke-width="60"
                stroke-linejoin="round" />
            </svg>
            <span>{{ likesNum }}</span>
          </button>
        </footer>
      </article>

      <!-- ==================== 评论区 ==================== -->
      <section class="detail-card comment-card">
        <h2 class="section-title">评论 <em>({{ comments.length }})</em></h2>

        <!-- 发表评论 -->
        <div class="comment-editor">
          <el-input v-model="commentText" type="textarea" :rows="3" maxlength="200" show-word-limit resize="none"
            placeholder="说点什么吧..." />
          <div class="editor-footer">
            <el-button class="send-btn" round :loading="commentLoading" @click="submitComment">
              发表评论
            </el-button>
          </div>
        </div>

        <!-- 评论列表 -->
        <div v-if="comments.length" class="comment-list">
          <div v-for="item in comments" :key="item.id" class="comment-item">
            <el-avatar :src="item.avatar" :size="36">
              {{ (item.nickname || '匿')[0] }}
            </el-avatar>

            <div class="comment-body">
              <div class="comment-head">
                <span class="comment-name">{{ item.nickname || '匿名用户' }}</span>
                <span class="comment-time">{{ formatTime(item.createdAt) }}</span>
                <el-button class="comment-delete-btn" v-if="canDeleteComment(item)" text type="danger" size="small"
                  @click="removeComment(item)">
                  删除
                </el-button>
              </div>
              <p class="comment-text">{{ item.content }}</p>
            </div>
          </div>
        </div>

        <!-- 空状态 -->
        <el-empty v-else description="还没有评论，来抢沙发吧~" :image-size="90" />
      </section>

    </template>
  </div>
</template>

<style scoped>
/* ==================== 设计令牌 ==================== */
.detail-page {
  --c-primary: #00d03c;
  --c-primary-dark: #00bd36;
  --c-primary-soft: rgba(0, 208, 60, 0.12);
  --c-text: #1a1a24;
  --c-text-sub: #6b7280;
  --c-border: #eceef4;

  max-width: 820px;
  margin: 0 auto;
  padding: 0 4px 48px;
  box-sizing: border-box;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
  -webkit-font-smoothing: antialiased;
}

.page-toolbar {
  margin-bottom: 4px;
}

/* ==================== 卡片 ==================== */
.detail-card {
  background: #fff;
  border: 1px solid var(--c-border);
  border-radius: 20px;
  padding: 24px 28px;
  margin-bottom: 16px;
  box-sizing: border-box;
}

.state-card {
  padding: 60px 20px;
}

/* ==================== 作者区 ==================== */
.post-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin-bottom: 18px;
}

.author {
  display: flex;
  align-items: center;
  gap: 12px;
  cursor: pointer;
  min-width: 0;
}

.author:hover .author-name {
  color: var(--c-primary);
}

.author-meta {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.author-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--c-text);
  transition: color 0.2s;
}

.post-time {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--c-text-sub);
}

.status-tag {
  border-radius: 9999px;
}

/* ==================== 标题 & 正文 ==================== */
.post-title {
  margin: 0 0 16px;
  font-size: 22px;
  line-height: 1.4;
  font-weight: 700;
  letter-spacing: -0.02em;
  color: var(--c-text);
  word-break: break-word;
}

.post-content {
  font-size: 15px;
  line-height: 1.85;
  color: #333;
  word-break: break-word;
}

.post-content :deep(p) {
  margin: 0 0 12px;
}

.post-content :deep(img) {
  max-width: 100%;
  border-radius: 12px;
  display: block;
  margin: 12px 0;
}

.post-content :deep(a) {
  color: var(--c-primary);
  text-decoration: none;
}

.post-content :deep(blockquote) {
  margin: 12px 0;
  padding: 8px 16px;
  border-left: 3px solid var(--c-primary);
  background: #f8fdf9;
  color: #555;
}

.post-content :deep(ul),
.post-content :deep(ol) {
  padding-left: 22px;
  margin: 12px 0;
}

/* ==================== 图片 ==================== */
.post-images {
  display: grid;
  gap: 8px;
  margin: 18px 0 4px;
}

.post-images.cols-1 {
  grid-template-columns: 1fr;
  max-width: 480px;
}

.post-images.cols-2 {
  grid-template-columns: repeat(2, 1fr);
}

.post-images.cols-3 {
  grid-template-columns: repeat(3, 1fr);
}

.post-image {
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 12px;
  overflow: hidden;
  background: #f5f7fa;
  cursor: zoom-in;
  display: block;
}

.post-images.cols-1 .post-image {
  aspect-ratio: 4 / 3;
}

/* ==================== 位置 ==================== */
.post-location {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: 16px;
  padding: 6px 14px;
  border-radius: 9999px;
  background: var(--c-primary-soft);
  color: var(--c-primary-dark);
  font-size: 13px;
}

/* ==================== 操作条 ==================== */
.post-actions {
  display: flex;
  align-items: center;
  gap: 24px;
  margin-top: 22px;
  padding-top: 16px;
  border-top: 1px solid var(--c-border);
  justify-content: flex-end;
}

.action-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  border: none;
  border-radius: 9999px;
  background: transparent;
  color: var(--c-text-sub);
  font-size: 14px;
  cursor: pointer;
  transition: all 0.2s;
}

.action-btn:hover {
  background: #f5f7fa;
}

.action-btn:hover svg path {
  stroke: var(--c-primary);
}

.action-btn.is-liked {
  color: #ff2442;
  font-weight: 600;
}

.action-btn:disabled {
  cursor: not-allowed;
  opacity: 0.7;
}

.action-info {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  color: var(--c-text-sub);
}

/* ==================== 评论区 ==================== */
.section-title {
  margin: 0 0 18px;
  font-size: 17px;
  font-weight: 700;
  color: var(--c-text);
}

.section-title em {
  font-style: normal;
  font-weight: 400;
  font-size: 14px;
  color: var(--c-text-sub);
}

.comment-editor {
  margin-bottom: 24px;
}

.comment-editor :deep(.el-textarea__inner) {
  border-radius: 16px;
  background: #f7f8fa;
  border: 1px solid transparent;
  box-shadow: none;
  padding: 14px 16px;
  font-size: 14px;
  transition: all 0.3s;
}

.comment-editor :deep(.el-textarea__inner:focus) {
  background: #fff;
  border-color: var(--c-primary);
  box-shadow: 0 0 0 1px var(--c-primary) inset;
}

.editor-footer {
  display: flex;
  justify-content: flex-end;
  margin-top: 10px;
}

.send-btn {
  background: var(--c-primary) !important;
  border: none !important;
  color: #fff !important;
  font-weight: 600;
  padding: 0 24px;
  box-shadow: 0 6px 16px rgba(0, 208, 60, 0.25);
}

.send-btn:hover {
  background: var(--c-primary-dark) !important;
}

.comment-list {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.comment-item {
  display: flex;
  gap: 12px;
  padding-bottom: 18px;
  border-bottom: 1px solid #f4f5f8;
}

.comment-item:last-child {
  padding-bottom: 0;
  border-bottom: none;
}

.comment-body {
  flex: 1;
  min-width: 0;
}

.comment-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
}

.comment-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--c-text);
}

.comment-time {
  font-size: 12px;
  color: var(--c-text-sub);
}

.comment-delete-btn {
  margin-left: auto;
  flex-shrink: 0;
  /* 防止按钮被压缩换行 */
}

.comment-text {
  margin: 0;
  font-size: 14px;
  line-height: 1.7;
  color: #374151;
  word-break: break-word;
  white-space: pre-wrap;
}

/* ==================== 窄屏适配 ==================== */
@media (max-width: 640px) {
  .detail-card {
    padding: 18px 16px;
    border-radius: 16px;
  }

  .post-title {
    font-size: 19px;
  }
}
</style>