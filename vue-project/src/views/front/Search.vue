<script setup>
import { ref, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import request from '@/utils/request'
import PostCard from '@/components/PostCard.vue'
import { ElMessage } from 'element-plus'

const route = useRoute()
const keyword = ref(route.query.keyword || '')

const postList = ref([])
const loading = ref(false)
const lastCreatedAt = ref(null)
const noMore = ref(false)

const fetchData = async () => {
  if (!keyword.value || loading.value || noMore.value) return
  loading.value = true
  try {
    const res = await request.get('/posts/search', {
      params: { 
        size: 10, 
        lastCreatedAt: lastCreatedAt.value,
        keyword: keyword.value
      }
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
    ElMessage.error('搜索失败，请稍后再试')
  } finally {
    loading.value = false
  }
}

const handleScroll = (e) => {
  const { scrollTop, scrollHeight, clientHeight } = e.target
  if (scrollHeight - scrollTop - clientHeight < 50) fetchData()
}

watch(
  () => route.query.keyword,
  (newKeyword) => {
    if (newKeyword !== undefined) {
      keyword.value = newKeyword
      postList.value = []
      lastCreatedAt.value = null
      noMore.value = false
      fetchData()
    }
  }
)

onMounted(() => {
  fetchData()
})
</script>

<template>
  <div class="square-page" @scroll="handleScroll">
    <div class="search-header">
      <h2 class="search-title">搜索结果</h2>
      <p class="search-sub">
        为你找到与 "<span class="highlight">{{ keyword }}</span>" 相关的动态
      </p>
    </div>

    <div class="list-wrapper">
      <!-- 🌟 改成了单列排布 -->
      <div class="post-list">
        <PostCard v-for="post in postList" :key="post.id" :post="post" />
      </div>

      <div class="loading-state" v-if="loading">搜索中...</div>
      <div class="no-more" v-if="noMore && postList.length > 0">没有更多了</div>
      
      <el-empty 
        v-if="!loading && postList.length === 0" 
        description="没有找到相关动态，换个词试试吧" 
      />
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

.search-header {
  width: 100%;
  max-width: 800px; /* 统一改为 800px */
  margin: 0 auto;
  padding: 20px 24px 0;
  box-sizing: border-box;
}

.search-title {
  margin: 0 0 6px;
  font-size: 20px;
  font-weight: 600;
  color: #1a1a24;
}

.search-sub {
  margin: 0;
  font-size: 14px;
  color: #6b7280;
}

.highlight {
  color: #00d03c;
  font-weight: 600;
  padding: 0 4px;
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