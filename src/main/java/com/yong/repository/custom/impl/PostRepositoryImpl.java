package com.yong.repository.custom.impl;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Sort;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.MongoExpression;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.NearQuery;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.aggregation.*;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperationContext;

import com.mongodb.client.result.UpdateResult;
import com.yong.pojo.Follow;
import com.yong.pojo.LikeResult;
import com.yong.pojo.Post;
import com.yong.pojo.Post.PostComment;
import com.yong.repository.custom.PostCustomRepository;
import org.bson.Document;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Repository
public class PostRepositoryImpl implements PostCustomRepository {

        private final MongoTemplate mongoTemplate;

        PostRepositoryImpl(MongoTemplate mongoTemplate) {
                this.mongoTemplate = mongoTemplate;
        }

        @Override
        public void updateLocationById(String postId, String locationName, Double longitude, Double latitude) {
                GeoJsonPoint geo = new GeoJsonPoint(longitude, latitude);
                Post.PostLocation postLocation = new Post.PostLocation(locationName, geo);

                // 条件
                Query query = Query.query(Criteria.where("id").is(postId));

                // 要更新的字段
                Update update = new Update()
                                .set("location", postLocation);

                // 执行更新：更新第一条匹配的记录
                mongoTemplate.updateFirst(query, update, Post.class);
        }

        @Override
        public List<Post> findSquarePostByCursor(Integer size, LocalDateTime lastCreatedAt, String currentUserId) {
                // 1. 初始匹配：排除私密
                Criteria matchCriteria = Criteria.where("status").ne(1);

                // 将 LocalDateTime 转为东八区的 Date 对象
                if (lastCreatedAt != null) {
                        Date dateCursor = Date.from(lastCreatedAt.atZone(ZoneId.of("Asia/Shanghai")).toInstant());
                        matchCriteria = matchCriteria.and("created_at").lt(dateCursor);
                }

                // 2. 权限表达式
                String canViewJson = String.format("""
                                {$or: [
                                    {$eq: ["$status", 0]},
                                    {$and: [
                                        {$eq: ["$status", 2]},
                                        {$or: [
                                            {$gt: [{$size: "$follow_record"}, 0]},
                                            {$eq: ["$author_id", "%s"]}
                                        ]}
                                    ]},
                                    {$eq: ["$author_id", "%s"]}
                                ]}
                                """, currentUserId, currentUserId);

                Aggregation agg = Aggregation.newAggregation(
                                // 1. 基础过滤
                                Aggregation.match(matchCriteria),

                                // 2. 关联 follow 集合
                                Aggregation.lookup()
                                                .from("follow")
                                                .let(VariableOperators.Let.just(
                                                                VariableOperators.Let.ExpressionVariable
                                                                                .newVariable("author_id")
                                                                                .forField("author_id")))
                                                .pipeline(
                                                                Aggregation.match(
                                                                                new Criteria().andOperator(
                                                                                                Criteria.where("followee_id")
                                                                                                                .is("$$author_id"),
                                                                                                Criteria.where("follower_id")
                                                                                                                .is(currentUserId))))
                                                .as("follow_record"),

                                // 3. 计算 can_view 权限
                                Aggregation.addFields()
                                                .addField("can_view")
                                                .withValueOf(AggregationExpression
                                                                .from(MongoExpression.create(canViewJson)))
                                                .build(),

                                // 4. 过滤没有权限的帖子
                                Aggregation.match(Criteria.where("can_view").is(true)),

                                // 5. 投影
                                Aggregation.project()
                                                .andInclude("_id", "author_id", "author_info", "title", "content",
                                                                "images", "location", "likes_num", "status",
                                                                "created_at", "likes"),

                                // 6. 按发布时间倒序
                                Aggregation.sort(Sort.Direction.DESC, "created_at"),

                                // 7. 限制条数
                                Aggregation.limit(size != null && size > 0 ? Math.min(size, 50) : 10));

                // 8. 执行查询
                AggregationResults<Post> result = mongoTemplate.aggregate(agg, "post", Post.class);
                List<Post> posts = result.getMappedResults();

                // 9. 处理点赞状态
                if (posts != null && !posts.isEmpty()) {
                        for (Post post : posts) {
                                boolean isLiked = post.getLikes() != null && post.getLikes().contains(currentUserId);
                                post.setIsLike(isLiked);
                                post.setLikes(null);
                        }
                }

                return posts;
        }

        @Override
        public List<Post> findFollowingPostByCursor(Integer size, LocalDateTime lastCreatedAt, String currentUserId) {

                // 0. 参数保护：限制单页上限，防止大查询拖垮 DB
                int limit = (size == null || size <= 0) ? 10 : Math.min(size, 50);

                // 1. 初始匹配：排除私密 status=1，并按游标截断（字段名统一 created_at）
                Criteria matchCriteria = Criteria.where("status").ne(1);
                // 将 LocalDateTime 转为东八区的 Date 对象
                if (lastCreatedAt != null) {
                        Date dateCursor = Date.from(lastCreatedAt.atZone(ZoneId.of("Asia/Shanghai")).toInstant());
                        matchCriteria = matchCriteria.and("created_at").lt(dateCursor);
                }

                // 2. 用 MongoDB 表达式构建 is_follow_or_self（$size 加 $ifNull，防止字段缺失报错）
                String isFollowOrSelfJson = String.format("""
                                {$or: [
                                    {$eq: ["$author_id", "%s"]},
                                    {$gt: [{$size: {$ifNull: ["$follow_record", []]}}, 0]}
                                ]}
                                """, currentUserId);

                Aggregation agg = Aggregation.newAggregation(
                                // 阶段1：过滤私密 + 游标（最便宜的过滤先做）
                                Aggregation.match(matchCriteria),

                                // 阶段2：先按时间倒序
                                Aggregation.sort(Sort.Direction.DESC, "created_at"),

                                // 阶段3：pipeline 形式 lookup，条件必须包在 $expr 里，否则 $$author_id 会被当成普通字符串
                                Aggregation.lookup()
                                                .from("follow")
                                                .let(VariableOperators.Let.just(
                                                                VariableOperators.Let.ExpressionVariable
                                                                                .newVariable("author_id")
                                                                                .forField("author_id")))
                                                .pipeline(new AggregationOperation() {
                                                        @Override
                                                        public Document toDocument(
                                                                        AggregationOperationContext context) {
                                                                return new Document("$match", new Document("$expr",
                                                                                new Document("$and", List.of(
                                                                                                new Document("$eq", List
                                                                                                                .of("$followee_id",
                                                                                                                                "$$author_id")),
                                                                                                new Document("$eq", List
                                                                                                                .of("$follower_id",
                                                                                                                                currentUserId))))));
                                                        }
                                                })
                                                .as("follow_record"),

                                // 阶段4：计算 is_follow_or_self = 自己 OR 我关注了作者
                                Aggregation.addFields()
                                                .addField("is_follow_or_self")
                                                .withValueOf(AggregationExpression
                                                                .from(MongoExpression.create(isFollowOrSelfJson)))
                                                .build(),

                                // 阶段5：只保留自己或关注人的帖子
                                Aggregation.match(Criteria.where("is_follow_or_self").is(true)),

                                // 阶段6：投影，白名单只保留业务字段
                                Aggregation.project()
                                                .andInclude("_id", "author_id", "author_info", "title", "content",
                                                                "images", "location", "likes_num", "status",
                                                                "created_at", "likes"),

                                // 阶段7：游标分页截断（必须在过滤之后）
                                Aggregation.limit(limit));

                log.info("agg.toString():{}", agg.toString());

                // 8. 执行查询，获取映射后的 Post 列表
                AggregationResults<Post> result = mongoTemplate.aggregate(agg, "post", Post.class);
                List<Post> posts = result.getMappedResults();

                // 9. 遍历判断是否点过赞，并清理点赞 ID 数组
                if (posts != null && !posts.isEmpty()) {
                        for (Post post : posts) {
                                boolean isLiked = post.getLikes() != null && post.getLikes().contains(currentUserId);
                                post.setIsLike(isLiked);
                                // 置空，减小返回给前端的 JSON 体积
                                post.setLikes(null);
                        }
                }

                return posts;
        }

        @Override
        public List<Post> findNearbyPostByCursor(Integer size, LocalDateTime lastCreatedAt, double distance,
                        String currentUserId, double x, double y) {

                // 1. 基础过滤条件（排除私密 status=1，以及时间游标）
                Criteria matchCriteria = Criteria.where("status").ne(1);
                // 将 LocalDateTime 转为东八区的 Date 对象
                if (lastCreatedAt != null) {
                        Date dateCursor = Date.from(lastCreatedAt.atZone(ZoneId.of("Asia/Shanghai")).toInstant());
                        matchCriteria = matchCriteria.and("created_at").lt(dateCursor);
                }

                Query query = new Query(matchCriteria);

                // 2. 地理空间查询 NearQuery
                // 注意：MongoDB 中坐标顺序是 [经度, 纬度]，即 [x, y]
                Point point = new Point(x, y);
                NearQuery nearQuery = NearQuery.near(point)
                                .maxDistance(distance) // 距离范围（米）
                                .spherical(true) // 球面计算
                                .query(query); // 注入基础过滤条件

                // 3. can_view 聚合表达式
                AggregationExpression canViewExpr = BooleanOperators.Or.or(
                                // status=0 公开
                                ComparisonOperators.Eq.valueOf("status").equalToValue(0),
                                // status=2 且 follow_record 长度 > 0（当前用户是粉丝）
                                BooleanOperators.And.and(
                                                ComparisonOperators.Eq.valueOf("status").equalToValue(2),
                                                ComparisonOperators.Gt
                                                                .valueOf(ArrayOperators.Size
                                                                                .lengthOfArray("follow_record"))
                                                                .greaterThanValue(0)),
                                // 当前用户是作者本人
                                ComparisonOperators.Eq.valueOf("author_id").equalToValue(currentUserId));

                Aggregation agg = Aggregation.newAggregation(
                                // 阶段1：$geoNear（必须是管道的第一个阶段，且 location 需有 2dsphere 索引）
                                Aggregation.geoNear(nearQuery, "distance"),

                                // 阶段2：关联 follow 集合，只保留“当前用户 -> 该作者”的关注记录
                                Aggregation.lookup()
                                                .from("follow")
                                                .let(VariableOperators.Let.just(
                                                                VariableOperators.Let.ExpressionVariable
                                                                                .newVariable("authorId")
                                                                                .forField("author_id")))
                                                .pipeline(
                                                                Aggregation.match(
                                                                                Criteria.where("$expr").is(
                                                                                                BooleanOperators.And
                                                                                                                .and(
                                                                                                                                ComparisonOperators.Eq
                                                                                                                                                .valueOf("followee_id")
                                                                                                                                                .equalTo("$$authorId"),
                                                                                                                                ComparisonOperators.Eq
                                                                                                                                                .valueOf("follower_id")
                                                                                                                                                .equalToValue(currentUserId)))))
                                                .as("follow_record"),

                                // 阶段3：计算 can_view 权限
                                Aggregation.addFields()
                                                .addField("can_view")
                                                .withValue(canViewExpr)
                                                .build(),

                                // 阶段4：过滤掉无权限的帖子
                                Aggregation.match(Criteria.where("can_view").is(true)),

                                // 阶段5：投影（🔑 注意：增加了 "likes"，并将 "id" 改为 "_id"）
                                Aggregation.project()
                                                .andInclude("_id", "author_id", "author_info", "title", "content",
                                                                "images", "location", "likes_num", "status",
                                                                "created_at",
                                                                "distance", "likes"),

                                // 阶段6：按发布时间倒序（覆盖 $geoNear 默认的距离排序）
                                Aggregation.sort(Sort.Direction.DESC, "created_at"),

                                // 阶段7：限制返回条数
                                Aggregation.limit(size));

                // 8. 执行查询
                AggregationResults<Post> result = mongoTemplate.aggregate(agg, "post", Post.class);
                List<Post> posts = result.getMappedResults();

                // 9. 🔑 遍历判断是否点过赞，并清理点赞 ID 数组
                if (posts != null && !posts.isEmpty()) {
                        for (Post post : posts) {
                                // 判断 likes 集合是否不为空，且包含当前用户的 ID
                                boolean isLiked = post.getLikes() != null && post.getLikes().contains(currentUserId);

                                // 设置点赞状态
                                post.setIsLike(isLiked);

                                // 置空，防止庞大的点赞 ID 列表返回给前端，节省带宽
                                post.setLikes(null);
                        }
                }

                return posts;
        }

        @Override
        public List<Post> search(Integer size, LocalDateTime lastCreatedAt, String userId, String keyword) {
                // 1. 初始匹配：排除私密 status=1，并增加标题关键词模糊匹配
                Criteria matchCriteria = Criteria.where("title").regex(keyword, "i")
                                .and("status").ne(1);

                // 将 LocalDateTime 转为东八区的 Date 对象
                if (lastCreatedAt != null) {
                        Date dateCursor = Date.from(lastCreatedAt.atZone(ZoneId.of("Asia/Shanghai")).toInstant());
                        matchCriteria = matchCriteria.and("created_at").lt(dateCursor);
                }

                // 2. 用 MongoDB 表达式 JSON 构建 can_view
                String canViewJson = String.format("""
                                {$or: [
                                    {$eq: ["$status", 0]},
                                    {$and: [
                                        {$eq: ["$status", 2]},
                                        {$gt: [{$size: "$follow_record"}, 0]}
                                    ]},
                                    {$eq: ["$author_id", "%s"]}
                                ]}
                                """, userId);

                Aggregation agg = Aggregation.newAggregation(
                                // 1. 基础过滤（关键词匹配、排除私密、时间游标）
                                Aggregation.match(matchCriteria),

                                // 2. 关联 follow 集合（加入 follower_id = currentUserId 限制）
                                Aggregation.lookup()
                                                .from("follow")
                                                .let(VariableOperators.Let.just(
                                                                VariableOperators.Let.ExpressionVariable
                                                                                .newVariable("author_id")
                                                                                .forField("author_id")))
                                                .pipeline(
                                                                Aggregation.match(
                                                                                new Criteria().andOperator(
                                                                                                Criteria.where("followee_id")
                                                                                                                .is("$$author_id"),
                                                                                                Criteria.where("follower_id")
                                                                                                                .is(userId) // 只查当前用户的关注记录
                                                                                )))
                                                .as("follow_record"),

                                // 3. 计算 can_view 权限（走 MongoExpression，不走 SpEL）
                                Aggregation.addFields()
                                                .addField("can_view")
                                                .withValueOf(AggregationExpression
                                                                .from(MongoExpression.create(canViewJson)))
                                                .build(),

                                // 4. 过滤没有权限的帖子
                                Aggregation.match(Criteria.where("can_view").is(true)),

                                // 5. 投影（🔑 修改点：增加 "likes"，"id" 改为 "_id"）
                                Aggregation.project()
                                                .andInclude("_id", "author_id", "author_info", "title", "content",
                                                                "images", "location", "likes_num", "status",
                                                                "created_at", "likes"),

                                // 6. 按发布时间倒序
                                Aggregation.sort(Sort.Direction.DESC, "created_at"),

                                // 7. 限制条数
                                Aggregation.limit(size));

                // 8. 执行查询
                AggregationResults<Post> result = mongoTemplate.aggregate(agg, "post", Post.class);
                List<Post> posts = result.getMappedResults();

                // 9. 🔑 遍历判断是否点过赞，并清理点赞 ID 数组
                if (posts != null && !posts.isEmpty()) {
                        for (Post post : posts) {
                                // 判断点赞列表是否包含当前搜索用户
                                boolean isLiked = post.getLikes() != null && post.getLikes().contains(userId);

                                // 设置点赞状态
                                post.setIsLike(isLiked);

                                // 置空，防止庞大的点赞 ID 列表返回给前端，节省带宽
                                post.setLikes(null);
                        }
                }

                return posts;
        }

        @Override
        public LikeResult like(String postId, String userId, Integer action) {
                // 点赞 (0)
                if (action != null && action == 0) {
                        // 条件：帖子ID匹配，且 likes 集合中【不包含】该用户（作者也可以给自己点赞）
                        Query query = Query.query(
                                        Criteria.where("id").is(postId).and("likes").ne(userId));

                        Update update = new Update()
                                        .addToSet("likes", userId)
                                        .inc("likes_num", 1);

                        Post updatedPost = mongoTemplate.findAndModify(
                                        query,
                                        update,
                                        FindAndModifyOptions.options().returnNew(true),
                                        Post.class);

                        if (updatedPost != null) {
                                return new LikeResult(updatedPost.getLikesNum(), true);
                        }
                }
                // 取消点赞 (1)
                else if (action != null && action == 1) {
                        // 条件：帖子ID匹配，且 likes 集合中【包含】该用户（作者也可以取消自己的赞）
                        Query query = Query.query(
                                        Criteria.where("id").is(postId).and("likes").is(userId));

                        Update update = new Update()
                                        .pull("likes", userId)
                                        .inc("likes_num", -1);

                        Post updatedPost = mongoTemplate.findAndModify(
                                        query,
                                        update,
                                        FindAndModifyOptions.options().returnNew(true),
                                        Post.class);

                        if (updatedPost != null) {
                                return new LikeResult(updatedPost.getLikesNum(), false);
                        }
                }

                // ================= 兜底处理（重复点击、帖子不存在场景） =================
                Post currentPost = mongoTemplate.findOne(Query.query(Criteria.where("id").is(postId)), Post.class);
                if (currentPost == null) {
                        throw new RuntimeException("帖子不存在");
                }

                // 作者同样可以点赞，状态正常判断即可
                boolean isLiked = currentPost.getLikes() != null && currentPost.getLikes().contains(userId);
                return new LikeResult(currentPost.getLikesNum(), isLiked);
        }

        @Override
        public List<Post> findMyPostByCursor(Integer size, LocalDateTime lastCreatedAt, String myId, String userId) {
                // 0. 分页参数兜底，Aggregation.limit(null) 会 NPE
                int limit = (size == null || size <= 0) ? 10 : Math.min(size, 50);

                // 1. 公共过滤：作者 + 时间游标
                Criteria matchCriteria = Criteria.where("author_id").is(userId);
                // 将 LocalDateTime 转为东八区的 Date 对象
                if (lastCreatedAt != null) {
                        Date dateCursor = Date.from(lastCreatedAt.atZone(ZoneId.of("Asia/Shanghai")).toInstant());
                        matchCriteria = matchCriteria.and("created_at").lt(dateCursor);
                }

                // 2. 可见性：自己看自己 → 不过滤；看别人 → 公开 + (粉丝可见)
                if (!Objects.equals(myId, userId)) {
                        // 单向判断：访问者 myId 是否关注了作者 userId
                        boolean followed = mongoTemplate.exists(
                                        Query.query(Criteria.where("follower_id").is(myId)
                                                        .and("followee_id").is(userId)),
                                        Follow.class);

                        if (followed) {
                                matchCriteria = matchCriteria.and("status").in(0, 2); // 公布 + 仅粉丝可见
                        } else {
                                matchCriteria = matchCriteria.and("status").is(0); // 只剩公布，私密和仅粉丝可见都被过滤
                        }
                }

                // 3. 管道
                Aggregation agg = Aggregation.newAggregation(
                                Aggregation.match(matchCriteria),

                                Aggregation.project()
                                                .andInclude("_id", "author_id", "author_info", "title", "content",
                                                                "images", "location", "likes_num", "likes", "status",
                                                                "created_at"),

                                // _id 作为第二排序键，避免同毫秒发布时顺序抖动
                                Aggregation.sort(Sort.by(Sort.Order.desc("created_at"), Sort.Order.desc("_id"))),

                                Aggregation.limit(limit));

                // 4. 执行查询
                AggregationResults<Post> result = mongoTemplate.aggregate(agg, "post", Post.class);
                List<Post> posts = result.getMappedResults();

                // 5. 🔑 遍历判断是否点过赞，并清理点赞 ID 数组
                if (posts != null && !posts.isEmpty()) {
                        for (Post post : posts) {
                                // 判断当前访问者 myId 是否在点赞列表里
                                boolean isLiked = post.getLikes() != null && post.getLikes().contains(myId);

                                // 设置点赞状态
                                post.setIsLike(isLiked);

                                // 置空，防止庞大的点赞 ID 列表返回给前端，节省带宽
                                post.setLikes(null);
                        }
                }

                return posts;
        }

        @Override
        public boolean addComment(String id, PostComment comment) {
                // 1. 查询条件：帖子 ID 匹配
                Query query = Query.query(Criteria.where("id").is(id));

                // 2. 更新操作：向 comments 数组 push 一条新评论
                Update update = new Update().push("comments", comment);

                // 3. 执行更新
                UpdateResult result = mongoTemplate.updateFirst(query, update, Post.class);

                // 4. 判断是否匹配并修改了数据
                return result.getMatchedCount() > 0;
        }

        @Override
        public Boolean deleteComment(String userId, String id, String commentId) {
                // 1. 构建极其严谨的查询条件
                Query query = Query.query(
                                Criteria.where("id").is(id)
                                                // 权限校验：要么当前人是贴主，要么当前人是评论发布者
                                                .orOperator(
                                                                Criteria.where("author_id").is(userId),
                                                                Criteria.where("comments").elemMatch(
                                                                                Criteria.where("id").is(commentId)
                                                                                                .and("user_id")
                                                                                                .is(userId))));

                // 2. 构建更新操作：从 comments 数组中移除指定 id 的评论
                Update update = new Update().pull("comments", Query.query(Criteria.where("id").is(commentId)));

                // 3. 执行更新
                UpdateResult result = mongoTemplate.updateFirst(query, update, Post.class);

                // 4. 如果 modifiedCount > 0，说明条件匹配并且成功删除了评论
                return result.getModifiedCount() > 0;
        }

}
