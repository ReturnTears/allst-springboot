package com.allst.springboot.domain.repo;

import com.allst.springboot.domain.entity.SecAclEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * ACL 条目查询。判定路径只取一个对象的全部条目，再在内存里比对主体与权限。
 */
public interface SecAclEntryRepository extends JpaRepository<SecAclEntry, Long> {

    List<SecAclEntry> findByObjectTypeAndObjectId(String objectType, String objectId);

    boolean existsByObjectTypeAndObjectIdAndPrincipalTypeAndPrincipalIdAndPermission(
            String objectType, String objectId, String principalType, String principalId, String permission);

    long deleteByObjectTypeAndObjectIdAndPrincipalTypeAndPrincipalIdAndPermission(
            String objectType, String objectId, String principalType, String principalId, String permission);
}