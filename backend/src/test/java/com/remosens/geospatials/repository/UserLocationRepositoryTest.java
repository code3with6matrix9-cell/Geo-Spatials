package com.remosens.geospatials.repository;

import com.remosens.geospatials.enums.LocationVisibility;
import com.remosens.geospatials.enums.RegistrantRole;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserLocationRepositoryTest {

    @Test
    void publicLocationsMethodHasNoVisibilityFilterParameter() throws NoSuchMethodException {
        Method method = UserLocationRepository.class.getMethod("findPublicLocations");

        assertTrue(method.getParameterCount() == 0);
    }

    @Test
    void publicQueryCannotBeCallerOverriddenByPrivateVisibility() throws NoSuchMethodException {
        Method method = UserLocationRepository.class.getMethod("findPublicLocations");
        Query query = method.getAnnotation(Query.class);

        assertNotEquals(null, query);
        String hql = query.value();
        assertTrue(hql.contains(LocationVisibility.APPROXIMATE.name()));
        assertTrue(hql.contains(LocationVisibility.PUBLIC.name()));
        assertFalse(hql.contains(" :visibilities"));
        assertFalse(Arrays.stream(method.getParameters())
                .map(Parameter::getType)
                .anyMatch(LocationVisibility.class::equals));
    }

    @Test
    void roleFilterPublicQueryDoesNotAcceptVisibilityFilter() throws NoSuchMethodException {
        Method method = UserLocationRepository.class.getMethod(
                "findPublicLocationsByRole", RegistrantRole.class);

        assertTrue(method.getParameterCount() == 1);
        assertFalse(Arrays.stream(method.getParameters())
                .map(Parameter::getType)
                .anyMatch(LocationVisibility.class::equals));
    }
}
