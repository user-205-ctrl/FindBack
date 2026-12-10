package com.findback.dao;

import com.findback.model.Admin;
import com.findback.model.Student;
import com.findback.model.User;
import com.findback.model.UserRole;
import com.findback.model.UserStatus;

import java.sql.Connection;
import java.util.List;
import java.util.Optional;

/** 供账号管理及认证使用的用户数据访问。 */
public interface UserDao {
    long insert(User user);

    boolean insertStudentIfAvailable(Student student);

    boolean insertFirstAdministrator(Admin admin);

    boolean hasAdministrator();

    /** 同时匹配用户名和学号；旧数据若有多个匹配账号，返回空。 */
    Optional<User> findByLoginIdentifier(String identifier);

    Optional<User> findById(long id);
    List<Long> findActiveReviewerIds(Connection connection);

    Optional<User> findByUsername(String username);

    Optional<User> findByStudentNumber(String studentNumber);

    boolean update(User user);

    UserCounts countAccounts();
    QueryRows<ManagedUser> searchAccounts(String keyword, UserRole role, UserStatus state, long offset, int limit);
    Activity activity(long id);
    boolean changeStudentStatus(Connection connection, long id, UserStatus expected, UserStatus next);
    boolean updateProfile(Connection connection, long id, String nickname, String contact);
    boolean replacePassword(Connection connection, long id, String oldHash, String oldSalt, String hash, String salt);

    record UserCounts(long total, long active, long disabled) { }
    record Activity(long posts, long claims, long returns, long itemReviews, long claimReviews) { }
    record ManagedUser(long id, String username, String nickname, UserRole role, UserStatus status,
                       java.time.LocalDateTime registeredAt, long posts, long claims) { }
}
