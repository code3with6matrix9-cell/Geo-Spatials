package com.remosens.geospatials.repository.v2;

import com.remosens.geospatials.entity.v2.UserProfile;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Repository
public class UserProfilePublicMapRepositoryImpl
        implements UserProfilePublicMapRepository {

    private static final String ELIGIBILITY_PREDICATES = """
            p.mapVisible = true
              and p.profileCompleted = true
              and u.emailVerified = true
              and p.publicLatitude is not null
              and p.publicLongitude is not null
              and p.publicLatitude between -90.0 and 90.0
              and p.publicLongitude between -180.0 and 180.0
            """;

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<UserProfile> findEligibleMapUsers(
            AccountType accountType,
            String country,
            String state,
            String city,
            Technology technology,
            String search,
            Pageable pageable
    ) {
        StringBuilder where = new StringBuilder(ELIGIBILITY_PREDICATES);
        Map<String, Object> parameters = new LinkedHashMap<>();

        if (accountType != null) {
            where.append(" and u.accountType = :accountType");
            parameters.put("accountType", accountType);
        }
        if (hasText(country)) {
            where.append(" and lower(trim(p.country)) = :country");
            parameters.put("country", country.trim().toLowerCase(Locale.ROOT));
        }
        if (hasText(state)) {
            where.append(" and lower(trim(p.state)) = :state");
            parameters.put("state", state.trim().toLowerCase(Locale.ROOT));
        }
        if (hasText(city)) {
            where.append(" and lower(trim(p.city)) = :city");
            parameters.put("city", city.trim().toLowerCase(Locale.ROOT));
        }
        if (technology != null) {
            where.append(" and exists ("
                    + "select t from p.technologies t where t = :technology"
                    + ")");
            parameters.put("technology", technology);
        }
        if (hasText(search)) {
            where.append(" and (");

            // u.fullName is always public (user entity, not account-type-dependent)
            where.append(searchPredicate("u.fullName"));

            // institution: only LEARNER has it visible (required for learners,
            // forbidden for TRAINER, PARTNER, ACADEMIA)
            if (accountType == null || accountType == AccountType.LEARNER) {
                where.append(" or " + searchPredicate("coalesce(p.institution, '')"));
            }

            // organisation: allowed for TRAINER and ACADEMIA; forbidden for LEARNER and PARTNER
            if (accountType == null || accountType == AccountType.TRAINER
                    || accountType == AccountType.ACADEMIA) {
                where.append(" or " + searchPredicate("coalesce(p.organisation, '')"));
            }

            // organisationName is forbidden for ALL account types (per ProfileValidator),
            // so it is intentionally omitted from the public search predicate.

            // designation: allowed for TRAINER and PARTNER; forbidden for LEARNER and ACADEMIA
            if (accountType == null || accountType == AccountType.TRAINER
                    || accountType == AccountType.PARTNER) {
                where.append(" or " + searchPredicate("coalesce(p.designation, '')"));
            }

            // description: allowed for LEARNER and ACADEMIA; forbidden for PARTNER
            if (accountType == null || accountType == AccountType.LEARNER
                    || accountType == AccountType.ACADEMIA) {
                where.append(" or " + searchPredicate("coalesce(p.description, '')"));
            }

            // bio is forbidden for ALL account types (per ProfileValidator),
            // so it is intentionally omitted from the public search predicate.

            where.append(")");
            parameters.put("search", "%" + escapeLike(search.trim()) + "%");
        }

        TypedQuery<Long> countQuery = entityManager.createQuery(
                "select count(p) from UserProfile p join p.user u where " + where,
                Long.class
        );
        applyParameters(countQuery, parameters);
        long total = countQuery.getSingleResult();
        if (total == 0 || pageable.isUnpaged()) {
            return new PageImpl<>(List.of(), pageable, total);
        }

        TypedQuery<UserProfile> contentQuery = entityManager.createQuery(
                "select p from UserProfile p join fetch p.user u where "
                        + where
                        + " order by p.updatedAt desc, p.publicId asc",
                UserProfile.class
        );
        applyParameters(contentQuery, parameters);
        contentQuery.setFirstResult(Math.toIntExact(pageable.getOffset()));
        contentQuery.setMaxResults(pageable.getPageSize());
        return new PageImpl<>(contentQuery.getResultList(), pageable, total);
    }

    private static String searchPredicate(String fieldExpression) {
        return "lower(" + fieldExpression + ") like :search escape '!'";
    }

    private static void applyParameters(
            TypedQuery<?> query,
            Map<String, Object> parameters
    ) {
        parameters.forEach(query::setParameter);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String escapeLike(String value) {
        return value.toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }
}
