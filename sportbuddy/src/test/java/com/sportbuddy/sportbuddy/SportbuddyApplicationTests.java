package com.sportbuddy.sportbuddy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.sportbuddy.sportbuddy.repository.SportsFieldRepository;
import org.springframework.http.MediaTypeFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:sportbuddy;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class SportbuddyApplicationTests {

    @MockitoBean
    SportsFieldRepository sportsFieldRepository;

    @Test
    void applicationContextLoadsWithTheCompletePersistenceModel() {
    }

    @Test
    void filterModuleUsesJavaScriptMediaType() {
        assertEquals("javascript",
                MediaTypeFactory.getMediaType("match-filter.mjs").orElseThrow().getSubtype());
    }
}
