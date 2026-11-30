package com.yong.service.impl;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.yong.pojo.Follow;
import com.yong.pojo.User;

import com.yong.repository.FollowRepository;
import com.yong.repository.UserRepository;

import com.yong.service.UserService;
import com.yong.utils.JwtUtils;

import cn.hutool.crypto.digest.BCrypt;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final FollowRepository followRepository;

    UserServiceImpl(UserRepository userRepository, FollowRepository followRepository) {
        this.userRepository = userRepository;
        this.followRepository = followRepository;
    }

    // 登录
    @Override
    public User login(User user) {
        // 1.通过用户名查询用户，判断用户名是否存在
        List<User> list = userRepository.findByUsername(user.getUsername());

        // 2.如果成功，组装登录成功信息
        if (list != null && !list.isEmpty()) {
            User s = list.get(0);
            // 2.校验密码：明文 vs 数据库密文
            boolean match = BCrypt.checkpw(user.getPassword(), s.getPassword());
            if (match) {
                // 生成JWT令牌
                Map<String, Object> claims = new HashMap<>();
                claims.put("id", s.getId());
                claims.put("username", s.getUsername());
                String jwt = JwtUtils.generateToken(claims);
                s.setToken(jwt);
                s.setPassword("");// 设置返回的密码为空，保护密码不泄露
                log.info("登录成功，用户信息：{}", s);
                return s;
            }
        }
        // 3.如果失败，返回空
        return null;
    }

    // 新增用户
    @Override
    public void save(User user) throws Exception {
        // 加密：gensalt() 生成随机盐，hashpw 返回 60 位密文
        String rawPassword = user.getPassword();
        String encrypted = BCrypt.hashpw(rawPassword, BCrypt.gensalt());
        user.setPassword(encrypted);
        user.setCreatedAt(LocalDateTime.now());
        userRepository.save(user);// 保存用户基本信息
    }

    // 修改用户密码 成功：true，失败：false
    @Override
    public boolean updatePassword(User user, String token) {
        // 只修改Token里的用户
        Map<String, Object> claims = JwtUtils.parseToken(token);
        List<User> list = userRepository.findByUsername((String) claims.get("username"));
        // 用户名不存在
        if (list == null || list.isEmpty()) {
            return false;
        }

        User user2 = list.get(0);
        // token的信息对不上
        if (!Objects.equals(user2.getId(), claims.get("id")) || !Objects.equals(claims.get("id"), user.getId()))
            return false;

        // 校验密码：明文 vs 数据库密文
        boolean match = BCrypt.checkpw(user.getPassword(), user2.getPassword());
        if (!match)
            return false;

        // 更新密码
        String rawPassword = user.getNewPassword();// 加密：gensalt() 生成随机盐，hashpw 返回 60 位密文
        String encrypted = BCrypt.hashpw(rawPassword, BCrypt.gensalt());
        user.setPassword(encrypted);
        userRepository.updatePasswordById(user);
        return true;
    }

    // 根据id查询用户信息
    @Override
    public User getInfo(String id, String token) {
        Map<String, Object> claims = JwtUtils.parseToken(token);
        User usermy = userRepository.findById((String) claims.get("id")).orElse(null);
        User user = userRepository.findById(id).orElse(null);
        if (user != null) {
            user.setPassword(null);
            if (usermy != null && usermy != user) {
                log.info("我：{},对方：{}", usermy.getId(), user.getId());
                Follow follow = followRepository.findByFollowerIdAndFolloweeId(usermy.getId(), user.getId());
                if (follow != null) {
                    user.setIsFollowing(true);// 关注了
                } else {
                    user.setIsFollowing(false);// 没关注
                }
            }
        }

        return user;
    }

    // 修改用户信息
    @Override
    public void updateProfileById(User user) {
        log.info("service层：{}", user);
        userRepository.updateProfileById(user);
    }

    // 根据id修改经纬度
    @Override
    public void updateLocationById(String token, Double longitude, Double latitude) {
        Map<String, Object> claims = JwtUtils.parseToken(token);
        String userId = (String) claims.get("id");
        userRepository.updateLocationById(userId, longitude, latitude);
    }

    // 查找用户名是否重复
    @Override
    public boolean isUsernameExist(String username) {
        return userRepository.isUsernameExist(username);
    }

    // 关注/取关
    @Override
    public Boolean selectFollow(String token, String targetUserId, Integer action) {
        Map<String, Object> claims = JwtUtils.parseToken(token);
        String userId = (String) claims.get("id");

        // 1. 基础校验：不能关注自己
        if (userId.equals(targetUserId)) {
            throw new RuntimeException("不能关注自己");
        }

        // 3. 查询当前关注关系
        Follow existingFollow = followRepository.findByFollowerIdAndFolloweeId(userId, targetUserId);

        if (action == 0) { // ================== 关注逻辑 ==================
            if (existingFollow != null) {
                log.info("已关注");
                return true; // 已经关注过了，直接返回 true（保证接口幂等性）
            }

            // 组装关注关系文档并保存
            Follow newFollow = Follow.builder()
                    .followerId(userId)
                    .followeeId(targetUserId)
                    .createdAt(LocalDateTime.now())
                    .build();

            log.info("newFollow:{}", newFollow);

            try {
                followRepository.insertFollow(newFollow);
            } catch (DuplicateKeyException e) {
                log.error("触发 DuplicateKeyException 唯一索引冲突", e);
                // 防并发兜底：两个请求同时查不到，同时插入，数据库唯一索引会拦截第二个
                return true;
            }

            // 更新双方统计数（原子操作）
            userRepository.updateStats(userId, 1, 0); // 当前用户关注数 +1
            userRepository.updateStats(targetUserId, 0, 1); // 目标用户粉丝数 +1

            return true;

        } else if (action == 1) { // ================== 取关逻辑 ==================
            if (existingFollow == null) {
                return false; // 本来就没关注，直接返回 false
            }

            // 删除关注关系
            followRepository.delete(existingFollow);

            // 更新双方统计数（原子操作）
            userRepository.updateStats(userId, -1, 0); // 当前用户关注数 -1
            userRepository.updateStats(targetUserId, 0, -1); // 目标用户粉丝数 -1

            return false;
        }

        throw new RuntimeException("非法的 action 参数");

    }

    // 获取关注/被关注列表
    @Override
    public List<User> relations(String keyword, Integer type, Integer size, LocalDateTime lastCreatedAt, String token) {
        Integer safeSize = (size == null || size <= 0) ? 10 : Math.min(size, 50); // 最大拉取 50 条

        log.info("keyword:{}", keyword);
        // 对用户输入的关键词进行转义，防止正则注入 (比如用户输入 `.*` 会导致全表扫描)
        String safeKeyword = null;
        if (!Objects.equals(keyword, "") && !Objects.equals(keyword, null)) {
            safeKeyword = Pattern.quote(keyword);
        }

        Map<String, Object> claims = JwtUtils.parseToken(token);
        String userId = (String) claims.get("id");

        log.info("safeKeyword:{},safeSize:{},lastCreatedAt:{},userId:{},type:{}", safeKeyword, safeSize, lastCreatedAt,
                userId, type);

        return userRepository.relations(safeKeyword, safeSize, lastCreatedAt, userId, type);
    }

}
