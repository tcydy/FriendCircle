<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import request from '@/utils/request'
import PostCard from '@/components/PostCard.vue'

const postList = ref([])
const loading = ref(false)
const lastCreatedAt = ref(null) 
const noMore = ref(false)       
const isFetching = ref(false) // 🌟 新增：一个绝对锁，防止并发触发

const fetchData = async () => {
  // 拦截条件：正在请求、已经没有更多、或者被锁住了
  if (loading.value || noMore.value || isFetching.value) return
  
  // 上锁
  loading.value = true
  isFetching.value = true
  
  try {
    const params = { size: 10 }
    if (lastCreatedAt.value) {
      params.lastCreatedAt = lastCreatedAt.value
    }

    const res = await request.get('/posts/square', { params })
    
    if (res.code === 1) {
      // 如果返回的数组为空，或者少于 10 条，说明彻底没有数据了
      const newData = res.data || []
      if (newData.length < 10) {
        noMore.value = true
      }
      
      // 🌟 极强的去重逻辑：只把没见过的 id 留下来
      const existingIds = postList.value.map(item => item.id)
      const validData = newData.filter(item => item && item.id && !existingIds.includes(item.id))
      
      // 只有真的有新数据才追加
      if (validData.length > 0) {
        postList.value.push(...validData)
        // 🌟 正确的时间更新逻辑：保留 T，去掉毫秒
        let lastTime = validData[validData.length - 1].createdAt
        
        if (lastTime) {
          // 如果后端需要精确到秒：把 .473 截掉
          // 结果变成：2026-11-30T10:24:38
          lastTime = lastTime.substring(0, 19) 
        }
        
        lastCreatedAt.value = lastTime
        console.log("🚀 发送给后端的游标时间：", lastCreatedAt.value)
      } else if (newData.length > 0) {
        // 如果返回了数据，但全被去重过滤了，说明后端游标逻辑有问题，必须停止请求
        noMore.value = true
      }
    }
  } catch (error) {
    console.error("请求出错了：", error) 
  } finally {
    // 解锁
    loading.value = false
    // 🌟 关键：延迟 200ms 解锁，防止网络刚回来、滚动条还在底部的瞬间又触发请求
    setTimeout(() => {
      isFetching.value = false
    }, 200)
  }
}

// 滚动监听
const handleScroll = (e) => {
  const { scrollTop, scrollHeight, clientHeight } = e.target
  // 距离底部不足 100px 触发
  if (scrollHeight - scrollTop - clientHeight < 100) {
    fetchData()
  }
}

onMounted(() => {
  const scrollContainer = document.querySelector('.admin-content')
  if (scrollContainer) {
    scrollContainer.addEventListener('scroll', handleScroll)
  }
  fetchData()
})

onUnmounted(() => {
  const scrollContainer = document.querySelector('.admin-content')
  if (scrollContainer) {
    scrollContainer.removeEventListener('scroll', handleScroll)
  }
})
</script>

<template>
  <div class="square-page">
    <div class="list-wrapper">
      <div class="post-grid">
        <PostCard v-for="post in postList" :key="post.id" :post="post" />
      </div>

      <!-- 当没有更多数据时，才显示"没有更多了" -->
      <div class="loading-state" v-if="loading">加载中...</div>
      <div class="no-more" v-if="noMore && postList.length > 0">已经到底啦~</div>
      
      <el-empty v-if="!loading && postList.length === 0" description="暂无动态" />
    </div>
  </div>
</template>

<style scoped>
.square-page {
  width: 100%;
  box-sizing: border-box;
}

.list-wrapper {
  width: 100%;
  padding: 20px 24px 40px;
  box-sizing: border-box;
}

.post-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 16px;
  width: 100%;
  max-width: 1400px;
  margin: 0 auto;
}

.loading-state, .no-more {
  text-align: center;
  color: #9ca3af;
  padding: 20px 0;
  font-size: 14px;
  width: 100%;
  grid-column: 1 / -1; /* 确保文字占满整行 */
}
</style>