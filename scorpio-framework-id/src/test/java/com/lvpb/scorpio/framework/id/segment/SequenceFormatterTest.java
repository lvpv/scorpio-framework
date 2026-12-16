package com.lvpb.scorpio.framework.id.segment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SequenceFormatterTest {

    @Test
    void formatPadsAndHandlesNullPrefix() {
        assertThat(SequenceFormatter.format(null, 7, 4)).isEqualTo("0007");
        assertThat(SequenceFormatter.format("PO", 7, 4)).isEqualTo("PO0007");
    }

    @Test
    void formatPeriodic() {
        assertThat(SequenceFormatter.formatPeriodic("SN", "202611", 1, 6))
                .isEqualTo("SN-202611-000001");
        assertThat(SequenceFormatter.formatPeriodic(null, "202611", 1, 6))
                .isEqualTo("202611-000001");
    }
}
