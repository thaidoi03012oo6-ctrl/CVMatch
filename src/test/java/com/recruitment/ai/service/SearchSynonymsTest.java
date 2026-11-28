package com.recruitment.ai.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class SearchSynonymsTest {
    @Test
    void expandsAccentedAndUnaccentedVietnameseJobNames() {
        assertThat(SearchSynonyms.expand("tai xe")).contains("tài xế", "driver");
        assertThat(SearchSynonyms.expand("kỹ sư phần mềm")).contains("software engineer");
        assertThat(SearchSynonyms.expand("architect")).contains("kiến trúc sư");
    }
}
