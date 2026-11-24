package com.saeed.user;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Requires running MySQL container (journal-db)")
class UserApplicationTests {

    @Test
    void contextLoads() {
    }
}
