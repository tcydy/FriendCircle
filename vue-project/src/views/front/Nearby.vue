<script setup>
import { ref, onMounted } from 'vue'
import request from '@/utils/request'
import PostCard from '@/components/PostCard.vue'
import { ElMessage } from 'element-plus'

const postList = ref([])
const loading = ref(false)
const lastCreatedAt = ref(null)
const noMore = ref(false)

const distance = ref(5000)

const updateLocation = () => {
  return new Promise((resolve) => {
    if (!navigator.geolocation) {
      console.warn('浏览器不支持定位')
      return resolve()
    }
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        try {
          await request.put('/users/location', {
            longitude: pos.coords.longitude,
            latitude: pos.coords.latitude
          }, {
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

const fetchData = async () => {
  if (loading.value || noMore.value) return
  loading.value = true
  try {
    const res = await request.get('/posts/nearby', {
      params: { 
        size: 10, 
        lastCreatedAt: lastCreatedAt.value,
        distance: distance.value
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

const handleDistanceChange = () => {
  postList.value = []
  lastCreatedAt.value = null
  noMore.value = false
  fetchData()
}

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
    <div class="page-header">
      <div class="header-left">
        <h2 class="page-title">📍 附近动态</h2>
        <p class="page-sub">看看周围的小伙伴都在分享什么</p>
      </div>
      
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
      <!-- 🌟 改成了单列排布 -->
      <div class="post-list">
        <PostCard v-for="post in postList" :key="post.id" :post="post" />
      </div>

      <div class="loading-state" v-if="loading">加载中...</div>
      <div class="no-more" v-if="noMore && postList.length > 0">没有更多了</div>
      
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

.page-header {
  width: 100%;
  max-width: 800px; /* 统一改为 800px */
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

.list-wrapper {
  width: 100%;
  padding: 0 24px 40px;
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