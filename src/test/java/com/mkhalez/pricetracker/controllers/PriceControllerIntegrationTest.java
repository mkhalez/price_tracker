package com.mkhalez.pricetracker.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mkhalez.pricetracker.TestcontainersConfiguration;
import com.mkhalez.pricetracker.domain.jpa.entity.PriceEntity;
import com.mkhalez.pricetracker.domain.repositories.PriceRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = "app.binance.poll-interval=PT1H")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PriceControllerIntegrationTest {
    private static final String SYMBOL = "BNBUSDT";
    private static final String FROM = "2026-12-30T12:00:00Z";
    private static final String TO = "2026-12-30T12:01:00Z";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PriceRepository priceRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.execute("DELETE FROM prices");
    }

    @Test
    void returnsLatestPrice() throws Exception {
        save(SYMBOL, "100", "2026-12-30T12:00:00Z");
        save(SYMBOL, "101.5", "2026-12-30T12:00:30.789Z");
        save("ETHUSDT", "2000", "2026-12-30T12:00:45Z");

        MvcResult result = mockMvc.perform(get("/api/v1/prices/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.symbol").value(SYMBOL))
                .andExpect(jsonPath("$.fetchedAt").value("2026-12-30T12:00:30Z"))
                .andReturn();

        assertThat(readBody(result).get("price").decimalValue()).isEqualByComparingTo("101.5");
        assertThat(readBody(result).get("price").asText()).isEqualTo("101.5");
    }

    @Test
    void returnsNotFoundWhenLatestPriceIsMissing() throws Exception {
        mockMvc.perform(get("/api/v1/prices/latest"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void returnsAveragePriceForRange() throws Exception {
        save(SYMBOL, "100", "2026-12-30T12:00:00Z");
        save(SYMBOL, "200", "2026-12-30T12:00:30Z");
        save(SYMBOL, "300", "2026-12-30T12:01:00Z");
        save(SYMBOL, "500", "2026-12-30T12:01:01Z");
        save("ETHUSDT", "1000", "2026-12-30T12:00:30Z");

        MvcResult result = mockMvc.perform(
                        get("/api/v1/prices/average").param("from", FROM).param("to", TO))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(readBody(result).get("averagePrice").decimalValue()).isEqualByComparingTo("200");
        assertThat(readBody(result).get("averagePrice").asText()).isEqualTo("200");
    }

    @Test
    void acceptsFromAndToWithOffsetAndNormalizesToUtc() throws Exception {
        save(SYMBOL, "100", "2026-12-30T12:00:00Z");
        save(SYMBOL, "200", "2026-12-30T12:00:30Z");

        MvcResult result = mockMvc.perform(get("/api/v1/prices/average")
                        .param("from", "2026-12-30T15:00:00+03:00")
                        .param("to", "2026-12-30T15:01:00+03:00"))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(readBody(result).get("averagePrice").decimalValue()).isEqualByComparingTo("150");
    }

    @Test
    void returnsNotFoundWhenNoPricesForAverage() throws Exception {
        mockMvc.perform(get("/api/v1/prices/average").param("from", FROM).param("to", TO))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidRangeAndRequestParameters() throws Exception {
        mockMvc.perform(get("/api/v1/prices/average").param("from", TO).param("to", FROM))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Parameter 'from' must not be after 'to'"));

        mockMvc.perform(get("/api/v1/prices/average").param("from", FROM))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.to").exists());

        mockMvc.perform(get("/api/v1/prices/average")
                        .param("from", "not-a-date")
                        .param("to", TO))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.from").exists());
    }

    @Test
    void returnsPricesPage() throws Exception {
        save(SYMBOL, "100", "2026-12-30T12:00:00Z");
        save(SYMBOL, "200", "2026-12-30T12:00:30Z");
        save(SYMBOL, "300", "2026-12-30T12:01:00Z");
        save(SYMBOL, "400", "2026-12-30T12:01:01Z");
        save("ETHUSDT", "1000", "2026-12-30T12:00:30Z");

        MvcResult firstPage = mockMvc.perform(get("/api/v1/prices")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].symbol").value(SYMBOL))
                .andExpect(jsonPath("$.items[0].fetchedAt").value("2026-12-30T12:01:00Z"))
                .andExpect(jsonPath("$.items[1].fetchedAt").value("2026-12-30T12:00:30Z"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andReturn();

        assertThat(readBody(firstPage).get("items").get(0).get("price").decimalValue())
                .isEqualByComparingTo("300");
        assertThat(readBody(firstPage).get("items").get(0).get("price").asText())
                .isEqualTo("300");

        mockMvc.perform(get("/api/v1/prices")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].fetchedAt").value("2026-12-30T12:00:00Z"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void usesDefaultPageAndSize() throws Exception {
        save(SYMBOL, "100", "2026-12-30T12:00:00Z");

        mockMvc.perform(get("/api/v1/prices").param("from", FROM).param("to", TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void rejectsInvalidPaginationParameters() throws Exception {
        mockMvc.perform(get("/api/v1/prices")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.page").exists());

        mockMvc.perform(get("/api/v1/prices")
                        .param("from", FROM)
                        .param("to", TO)
                        .param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.size").exists());
    }

    @Test
    void returnsTrends() throws Exception {
        save(SYMBOL, "100", "2026-12-30T12:00:00Z");
        save(SYMBOL, "150", "2026-12-30T12:00:30Z");
        save(SYMBOL, "200", "2026-12-30T12:01:00Z");

        mockMvc.perform(get("/api/v1/prices/trend").param("from", FROM).param("to", TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.symbol").value(SYMBOL))
                .andExpect(jsonPath("$.start_date").value("2026-12-30"))
                .andExpect(jsonPath("$.end_date").value("2026-12-30"))
                .andExpect(jsonPath("$.trend").value("UPWARD"));

        jdbcTemplate.execute("DELETE FROM prices");
        save(SYMBOL, "200", "2026-12-30T12:00:00Z");
        save(SYMBOL, "100", "2026-12-30T12:01:00Z");

        mockMvc.perform(get("/api/v1/prices/trend").param("from", FROM).param("to", TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trend").value("DOWNWARD"));

        jdbcTemplate.execute("DELETE FROM prices");
        save(SYMBOL, "100", "2026-12-30T12:00:00Z");
        save(SYMBOL, "100", "2026-12-30T12:01:00Z");

        mockMvc.perform(get("/api/v1/prices/trend").param("from", FROM).param("to", TO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trend").value("FLAT"));
    }

    @Test
    void returnsNotFoundWhenNoPricesForTrend() throws Exception {
        mockMvc.perform(get("/api/v1/prices/trend").param("from", FROM).param("to", TO))
                .andExpect(status().isNotFound());
    }

    private JsonNode readBody(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void save(String symbol, String price, String fetchedAt) {
        priceRepository.saveAndFlush(new PriceEntity(null, symbol, new BigDecimal(price), Instant.parse(fetchedAt)));
    }
}
