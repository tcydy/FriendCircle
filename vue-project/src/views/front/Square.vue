<script setup>
import { ref, onMounted } from 'vue'
import request from '@/utils/request'
import PostCard from '@/components/PostCard.vue'
import { ElMessage } from 'element-plus'

const postList = ref([])
const loading = ref(false)
const lastCreatedAt = ref(null)
const noMore = ref(false)

const fetchData = async () => {
  if (loading.value || noMore.value) return
  loading.value = true
  try {
    const res = await request.get('/posts/square', {
      params: { size: 10, lastCreatedAt: lastCreatedAt.value }
    })
    if (res.code === 1) {
      const newData = res.data || []
      if (newData.length < 10) noMore.value = true
      
      const validData = newData.filter(item => item && item.id)
      postList.value.push(...validData)
      
      if (validData.length > 0) {
        lastCreatedAt.value = validData[validData.length - 1].createdAt
      }
    }
  } catch (error) {
    console.error("请求出错了：", error) 
  } finally {
    loading.value = false
  }
}

const handleScroll = (e) => {
  const { scrollTop, scrollHeight, clientHeight } = e.target
  if (scrollHeight - scrollTop - clientHeight < 50) fetchData()
}

onMounted(() => fetchData())
</script>

<template>
  <div class="square-page" @scroll="handleScroll">
    <div class="list-wrapper">
      
      <!-- 网格布局 -->
      <div class="post-grid">
        <PostCard v-for="post in postList" :key="post.id" :post="post" />
      </div>

      <div class="loading-state" v-if="loading">加载中...</div>
      <div class="no-more" v-if="noMore && postList.length > 0">没有更多了</div>
      <el-empty v-if="!loading && postList.length === 0" description="暂无动态" />
    </div>
  </div>
</template>

<style scoped>
.square-page {
  height: 100%;
  width: 100%;
  overflow-y: auto;
  box-sizing: border-box;
}

.list-wrapper {
  width: 100%;
  padding: 20px 24px 40px;
  box-sizing: border-box;
}

/* ================= 核心：高密度响应式网格 ================= */
.post-grid {
  display: grid;
  /* 
     🌟 minmax(180px, 1fr) 控制列宽变小，列数变多
     比如 1200px 的宽度，大概能排下 5-6 列
  */
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 16px; /* 卡片间的间距 */
  width: 100%;
  max-width: 1400px; /* 放宽最大宽度，允许大屏幕展示更多列 */
  margin: 0 auto;
}

.loading-state, .no-more {
  text-align: center;
  color: #9ca3af;
  padding: 20px 0;
  font-size: 14px;
  width: 100%;
  /* 因为放在了 grid 外面，需要让它占满 */
  grid-column: 1 / -1; 
}
</style>