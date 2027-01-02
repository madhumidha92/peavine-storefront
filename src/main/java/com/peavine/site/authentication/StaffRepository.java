package com.peavine.site.authentication;

import java.util.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;

public interface StaffRepository extends JpaRepository<StaffUser, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StaffUser> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from StaffUser u where u.id=:id")
    Optional<StaffUser> lock(UUID id);
}
