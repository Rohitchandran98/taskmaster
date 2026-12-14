package com.airtribe.taskmaster.attachment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AttachmentServiceTest {

    @Test
    void filenamesAreReducedToASafeLastSegment() {
        assertThat(AttachmentService.sanitiseFilename("../../etc/passwd")).isEqualTo("passwd");
        assertThat(AttachmentService.sanitiseFilename("C:\\Users\\me\\report.pdf")).isEqualTo("report.pdf");
        assertThat(AttachmentService.sanitiseFilename("we\"ird\nname.txt")).isEqualTo("weirdname.txt");
        assertThat(AttachmentService.sanitiseFilename(null)).isEqualTo("file");
        assertThat(AttachmentService.sanitiseFilename("..")).isEqualTo("file");
        assertThat(AttachmentService.sanitiseFilename("a".repeat(300) + ".txt")).hasSize(255).endsWith(".txt");
    }
}
