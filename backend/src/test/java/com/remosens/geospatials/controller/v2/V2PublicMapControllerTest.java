package com.remosens.geospatials.controller.v2;

import com.remosens.geospatials.dto.v2.response.PublicMapFiltersResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUserResponse;
import com.remosens.geospatials.dto.v2.response.PublicMapUsersResponse;
import com.remosens.geospatials.enums.Technology;
import com.remosens.geospatials.enums.v2.AccountType;
import com.remosens.geospatials.exception.v2.ResourceNotFoundException;
import com.remosens.geospatials.exception.v2.GlobalExceptionHandler;
import com.remosens.geospatials.service.v2.PublicMapQuery;
import com.remosens.geospatials.service.v2.PublicMapService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class V2PublicMapControllerTest {

    @Mock
    private PublicMapService publicMapService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new V2PublicMapController(publicMapService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void usersEndpointReturnsPaginatedPublicDtoAndValidatesQuery() throws Exception {
        UUID publicId = UUID.randomUUID();
        PublicMapUsersResponse response = new PublicMapUsersResponse(
                List.of(new PublicMapUserResponse(
                        publicId.toString(),
                        "Person Example",
                        AccountType.TRAINER,
                        19.75,
                        75.71,
                        "India",
                        "Maharashtra",
                        "Pune",
                        "Senior Trainer",
                        "Geo Org",
                        "Trainer bio",
                        List.of(Technology.GIS)
                )),
                1,
                20,
                21,
                2,
                true
        );
        when(publicMapService.getUsers(any(PublicMapQuery.class)))
                .thenReturn(response);

        mockMvc.perform(get("/api/v2/map/users")
                        .param("accountType", "trainer")
                        .param("country", "India")
                        .param("state", "Maharashtra")
                        .param("city", "Pune")
                        .param("technology", "GIS")
                        .param("search", "geo")
                        .param("page", "1")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.users[0].publicId").value(publicId.toString()))
                .andExpect(jsonPath("$.data.users[0].displayName").value("Person Example"))
                .andExpect(jsonPath("$.data.users[0].accountType").value("TRAINER"))
                .andExpect(jsonPath("$.data.users[0].approximateLatitude").value(19.75))
                .andExpect(jsonPath("$.data.users[0].approximateLongitude").value(75.71))
                .andExpect(jsonPath("$.data.users[0].technologies[0]").value("GIS"))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalElements").value(21))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.hasMore").value(true))
                .andExpect(jsonPath("$.data.users[0].email").doesNotExist())
                .andExpect(jsonPath("$.data.users[0].mobileNumber").doesNotExist())
                .andExpect(jsonPath("$.data.users[0].latitude").doesNotExist())
                .andExpect(jsonPath("$.data.users[0].longitude").doesNotExist());

        ArgumentCaptor<PublicMapQuery> captor =
                ArgumentCaptor.forClass(PublicMapQuery.class);
        verify(publicMapService).getUsers(captor.capture());
        PublicMapQuery query = captor.getValue();
        assertEquals(AccountType.TRAINER, query.accountType());
        assertEquals("India", query.country());
        assertEquals("Maharashtra", query.state());
        assertEquals("Pune", query.city());
        assertEquals(Technology.GIS, query.technology());
        assertEquals("geo", query.search());
        assertEquals(1, query.page());
        assertEquals(20, query.size());
    }

    @Test
    void invalidFiltersReturn400AndNeverQueryService() throws Exception {
        mockMvc.perform(get("/api/v2/map/users")
                        .param("accountType", "INVALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/v2/map/users")
                        .param("technology", "INVALID"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v2/map/users")
                        .param("page", "-1"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v2/map/users")
                        .param("size", "101"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v2/map/users")
                        .param("country", "a".repeat(81)))
                .andExpect(status().isBadRequest());

        verify(publicMapService, never()).getUsers(any());
    }

    @Test
    void filtersEndpointReturnsDerivedOptions() throws Exception {
        when(publicMapService.getFilters()).thenReturn(
                new PublicMapFiltersResponse(
                        List.of(AccountType.LEARNER),
                        List.of("India"),
                        List.of(new PublicMapFiltersResponse.StateOption(
                                "India", "Maharashtra")),
                        List.of(new PublicMapFiltersResponse.CityOption(
                                "India", "Maharashtra", "Pune")),
                        List.of(Technology.GIS)
                )
        );

        mockMvc.perform(get("/api/v2/map/filters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accountTypes[0]").value("LEARNER"))
                .andExpect(jsonPath("$.data.countries[0]").value("India"))
                .andExpect(jsonPath("$.data.states[0].country").value("India"))
                .andExpect(jsonPath("$.data.states[0].name").value("Maharashtra"))
                .andExpect(jsonPath("$.data.cities[0].name").value("Pune"))
                .andExpect(jsonPath("$.data.technologies[0]").value("GIS"));
    }

    @Test
    void publicUserEndpointReturns404ForUnknownOrHiddenProfile() throws Exception {
        UUID publicId = UUID.randomUUID();
        when(publicMapService.getUser(publicId))
                .thenThrow(new ResourceNotFoundException("Map user not found"));

        mockMvc.perform(get("/api/v2/map/users/" + publicId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void publicUserEndpointRejectsMalformedPublicId() throws Exception {
        mockMvc.perform(get("/api/v2/map/users/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        verify(publicMapService, never()).getUser(any());
    }

    @Test
    void publicUserEndpointReturnsPublicDto() throws Exception {
        UUID publicId = UUID.randomUUID();
        when(publicMapService.getUser(publicId))
                .thenReturn(new PublicMapUserResponse(
                        publicId.toString(),
                        "Person Example",
                        AccountType.ACADEMIA,
                        13.08,
                        80.27,
                        "India",
                        "Tamil Nadu",
                        "Chennai",
                        "DEAN_HOD",
                        "Test University",
                        "Collaboration description",
                        List.of()
                ));

        String body = mockMvc.perform(get("/api/v2/map/users/" + publicId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publicId").value(publicId.toString()))
                .andExpect(jsonPath("$.data.accountType").value("ACADEMIA"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertTrue(body.contains("Test University"));
    }
}
