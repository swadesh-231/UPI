package com.upi.dto;

import java.util.List;

public record FlushResponse(
        int uploadsAttempted,
        List<FlushUploadResult> results
) {}
