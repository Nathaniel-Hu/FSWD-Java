package com.nathanielhu.fswd.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Database access for user accounts. Usernames and emails are stored in lowercase (see UserAccount.normalize). */
public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByUsername(String username);

    Optional<UserAccount> findByEmail(String email);

    Optional<UserAccount> findByEmailTokenHash(String emailTokenHash);

    Optional<UserAccount> findByPasswordTokenHash(String passwordTokenHash);

    boolean existsByEmail(String email);

    List<UserAccount> findByRole(Role role);

    List<UserAccount> findByAwaitingConfirmationFalseOrderByUsername();
}
