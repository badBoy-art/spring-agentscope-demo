package demo;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.*;

import org.apache.poi.ss.usermodel.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** 读取本地或在线 Excel，每个有效数据行形成一条可引用的知识。 */
@Component
class ExcelReader implements KnowledgeReader {
    /** 在线工作簿下载客户端，读取打包在应用内的文件时不会调用。 */
    private final KnowledgeHttp http;

    /**
     * 注入远程工作簿下载能力。
     *
     * @param http 按连接别名下载文件的客户端
     */
    ExcelReader(KnowledgeHttp http) {
        this.http = http;
    }

    /** 返回 EXCEL，供来源目录匹配电子表格配置。 */
    @Override
    public String type() {
        return "EXCEL";
    }

    /**
     * 按工作表首行定位编号、标题和正文列，跳过空行并保留来源标识。
     *
     * @param source 指定工作表、可选的列映射和文件位置的来源配置
     */
    @Override
    public List<KnowledgeSource.Document> read(KnowledgeSource source) throws IOException {
        var config = source.config();
        var format = new DataFormatter(Locale.CHINA);
        format.setUseCachedValuesForFormulaCells(true);
        var docs = new ArrayList<KnowledgeSource.Document>();
        try (var input = open(source); var workbook = WorkbookFactory.create(input)) {
            String name = config.required("sheet").asText();
            var sheet = workbook.getSheet(name);
            if (sheet == null || sheet.getPhysicalNumberOfRows() == 0) {
                throw new IOException("工作表不存在或为空：" + name);
            }
            var rows = sheet.iterator();
            Map<String, Integer> columns = new LinkedHashMap<>();
            for (Cell cell : rows.next()) {
                String label = format.formatCellValue(cell).strip();
                if (!label.isEmpty() && columns.put(label, cell.getColumnIndex()) != null) {
                    throw new IOException("重复的列名：" + label);
                }
            }
            String id = config.path("idColumn").asText("规则编号");
            String title = config.path("titleColumn").asText("业务场景");
            var fields = new ArrayList<String>();
            if (config.has("contentColumns")) {
                for (var field : config.get("contentColumns")) {
                    fields.add(field.asText());
                }
            } else {
                fields.addAll(columns.keySet());
                fields.removeAll(List.of(id, title));
            }
            if (!columns.containsKey(id) || !columns.containsKey(title) || fields.isEmpty()
                    || !columns.keySet().containsAll(fields)) {
                throw new IOException("Excel 列配置与表头不匹配");
            }
            while (rows.hasNext()) {
                Row row = rows.next();
                Map<String, String> values = new HashMap<>();
                columns.forEach((key, index) -> values.put(key, format.formatCellValue(row.getCell(index)).strip()));
                if (values.values().stream().allMatch(String::isEmpty)) {
                    continue;
                }
                if (values.get(id).isBlank() || values.get(title).isBlank()) {
                    throw new IOException("Excel 第 " + (row.getRowNum() + 1) + " 行缺少编号或标题");
                }
                var body = new StringJoiner("\n");
                for (var field : fields) {
                    if (!values.get(field).isEmpty()) {
                        body.add(field + "：" + values.get(field));
                    }
                }
                docs.add(new KnowledgeSource.Document(source.key(), values.get(id) + " " + values.get(title), body.toString()));
            }
        }
        return docs;
    }

    /**
     * 优先打开类路径下的工作簿，未指定本地文件时下载远程内容，由调用方关闭流。
     *
     * @param source 包含本地 file 或远程 connection 与 fileId 的来源
     */
    private java.io.InputStream open(KnowledgeSource source) throws IOException {
        var config = source.config();
        if (config.has("file")) {
            String file = KnowledgeHttp.segment(config.get("file").asText(""));
            if (!file.matches(".+\\.xlsx?")) {
                throw new IOException("需要 xls 或 xlsx 文件");
            }
            return new ClassPathResource("knowledge/" + file).getInputStream();
        }
        String fileId = KnowledgeHttp.segment(config.required("fileId").asText(""));
        return new ByteArrayInputStream(http.get(source, Map.of("fileId", fileId), Map.of()));
    }
}
