package com.saeed.message;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Requires running MySQL container (journal-db)")
class MessageApplicationTests {

    @Test
    void contextLoads() {
    }

}
