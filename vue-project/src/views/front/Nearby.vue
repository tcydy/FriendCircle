<script setup>
import { ref, onMounted } from 'vue'
import request from '@/utils/request'
import PostCard from '@/components/PostCard.vue'
import { ElMessage } from 'element-plus'

const postList = ref([])
const loading = ref(false)
const lastCreatedAt = ref(null)
const noMore = ref(false)

// 距离范围，默认 5000 米 (5km)
const distance = ref(5000)

// 1. 获取并更新用户位置（如果失败也静默放行）
const updateLocation = () => {
  return new Promise((resolve) => {
    if (!navigator.geolocation) {
      console.warn('浏览器不支持定位')
      return resolve()
    }
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        try {
                    // 先尝试把参数放到 Body 里（大部分情况下 @RequestBody 是接收 JSON 的）
          await request.put('/users/location', {
            longitude: pos.coords.longitude,
            latitude: pos.coords.latitude
          }, {
            // 同时保留 params，防止后端既要 URL 参数又要 Body
            params: {
              longitude: pos.coords.longitude,
              latitude: pos.coords.latitude
            }
          })
        } catch (error) {
          console.warn('更新位置接口报错', error)
        } finally {
          resolve() 
        }
      },
      (err) => {
        console.warn('用户拒绝定位或获取超时', err)
        resolve()
      },
      { timeout: 8000, enableHighAccuracy: true }
    )
  })
}

// 2. 请求附近动态
const fetchData = async () => {
  if (loading.value || noMore.value) return
  loading.value = true
  try {
    const res = await request.get('/posts/nearby', {
      params: { 
        size: 10, 
        lastCreatedAt: lastCreatedAt.value,
        distance: distance.value // 🌟 传入距离参数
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
  } finally {
    loading.value = false
  }
}

// 切换距离范围
const handleDistanceChange = () => {
  // 清空当前列表数据
  postList.value = []
  // 重置分页游标
  lastCreatedAt.value = null
  // 重置没有更多状态
  noMore.value = false
  // 重新请求
  fetchData()
}

// 滚动到底部加载
const handleScroll = (e) => {
  const { scrollTop, scrollHeight, clientHeight } = e.target
  if (scrollHeight - scrollTop - clientHeight < 50) fetchData()
}

onMounted(async () => {
  await updateLocation()
  fetchData()
})
</script>

<template>
  <div class="square-page" @scroll="handleScroll">
    <!-- 顶部标题和筛选说明 -->
    <div class="page-header">
      <div class="header-left">
        <h2 class="page-title">📍 附近动态</h2>
        <p class="page-sub">看看周围的小伙伴都在分享什么</p>
      </div>
      
      <!-- 距离筛选器 -->
      <div class="header-right">
        <span class="filter-label">范围：</span>
        <el-radio-group v-model="distance" @change="handleDistanceChange">
          <el-radio-button :value="1000">1km</el-radio-button>
          <el-radio-button :value="3000">3km</el-radio-button>
          <el-radio-button :value="5000">5km</el-radio-button>
          <el-radio-button :value="10000">10km</el-radio-button>
        </el-radio-group>
      </div>
    </div>

    <div class="list-wrapper">
      <!-- 网格布局 -->
      <div class="post-grid">
        <PostCard v-for="post in postList" :key="post.id" :post="post" />
      </div>

      <!-- 加载状态 -->
      <div class="loading-state" v-if="loading">加载中...</div>
      
      <!-- 没有更多 -->
      <div class="no-more" v-if="noMore && postList.length > 0">没有更多了</div>
      
      <!-- 空状态兜底 -->
      <el-empty 
        v-if="!loading && postList.length === 0" 
        :description="`附近 ${distance / 1000}km 内暂无动态`" 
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

/* ================= 顶部说明与筛选 ================= */
.page-header {
  width: 100%;
  max-width: 1400px;
  margin: 0 auto;
  padding: 20px 24px;
  box-sizing: border-box;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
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

.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-label {
  font-size: 14px;
  color: #6b7280;
}

/* 定制 el-radio-button 的样式，使其符合你的主题色 */
:deep(.el-radio-button__inner) {
  border-color: #e5e7eb;
  color: #6b7280;
  box-shadow: none;
}
:deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
  background-color: #00d03c;
  border-color: #00d03c;
  box-shadow: -1px 0 0 0 #00d03c;
}

/* ================= 核心：网格布局 ================= */
.list-wrapper {
  width: 100%;
  padding: 0 24px 40px;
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
  grid-column: 1 / -1;
}
</style>