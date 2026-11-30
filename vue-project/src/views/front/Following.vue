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
    const res = await request.get('/posts/following', {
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
    <div class="page-header">
      <h2 class="page-title">关注动态</h2>
      <p class="page-sub">这里是你关注的好友最新分享</p>
    </div>

    <div class="list-wrapper">
      <!-- 🌟 改成了单列排布 -->
      <div class="post-list">
        <PostCard v-for="post in postList" :key="post.id" :post="post" />
      </div>

      <div class="loading-state" v-if="loading">加载中...</div>
      <div class="no-more" v-if="noMore && postList.length > 0">没有更多了</div>
      
      <el-empty 
        v-if="!loading && postList.length === 0" 
        description="暂无关注动态，快去广场关注感兴趣的人吧" 
      >
        <el-button type="primary" round color="#00d03c" @click="$router.push('/front/square')">
          去广场逛逛
        </el-button>
      </el-empty>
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

.page-header {
  width: 100%;
  max-width: 800px; /* 统一改为 800px */
  margin: 0 auto;
  padding: 20px 24px 0;
  box-sizing: border-box;
}

.page-title {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 600;
  color: #1a1a24;
}

.page-sub {
  margin: 0;
  font-size: 14px;
  color: #6b7280;
}

.list-wrapper {
  width: 100%;
  padding: 20px 24px 40px;
  box-sizing: border-box;
}

/* 🌟 改成单列 */
.post-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
  width: 100%;
  max-width: 800px; 
  margin: 0 auto;
}

.loading-state, .no-more {
  text-align: center;
  color: #9ca3af;
  padding: 20px 0;
  font-size: 14px;
  width: 100%;
}
</style>