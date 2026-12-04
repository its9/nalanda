package com.nalanda.api.feature.excel;

import java.util.List;

/* Request, response, or domain data types used by the excel feature. */
record ExcelImportResponse(int imported, String source, String message) {
}

record TrainingMasterImportPreview(List<List<String>> rows) {
}
