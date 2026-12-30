package com.remosens.geospatials.repository;

import com.remosens.geospatials.entity.ConsentLinkToken;
import com.remosens.geospatials.enums.RegistrantRole;
import com.remosens.geospatials.enums.ConsentAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConsentLinkTokenRepository extends JpaRepository<ConsentLinkToken, UUID> {

    Optional<ConsentLinkToken> findByTokenHash(String tokenHash);

    boolean existsByTokenHash(String tokenHash);

    boolean existsByOwnerTypeAndOwnerIdAndRevokedAtIsNullAndUsedAtIsNull(
            RegistrantRole ownerType,
            UUID ownerId);

    List<ConsentLinkToken> findByOwnerTypeAndOwnerIdAndActionAndRevokedAtIsNullAndUsedAtIsNull(
            RegistrantRole ownerType,
            UUID ownerId,
            ConsentAction action);

    List<ConsentLinkToken> findByOwnerTypeAndOwnerIdAndRevokedAtIsNullAndUsedAtIsNull(
            RegistrantRole ownerType,
            UUID ownerId);
}
