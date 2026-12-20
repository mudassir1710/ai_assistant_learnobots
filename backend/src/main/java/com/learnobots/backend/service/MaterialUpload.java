package com.learnobots.backend.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

// All validation completes before creating a file or inserting a material.
record MaterialUpload(String title, String type, byte[] bytes, List<String> pages) {
    static final int MAX_BYTES = 10 * 1024 * 1024; // Spring multipart 10MB (10 MiB)
    static final int MAX_CHARS = 1_000_000;
    private static final int MAX_PAGES = 2_000;
    private static final int MAX_OPERATORS = 2_000_000;

    static MaterialUpload read(String title, MultipartFile file) {
        if (file == null || file.isEmpty()) throw new RequestValidationException("The file is empty.");
        if (file.getSize() > MAX_BYTES) throw new MaxUploadSizeExceededException(MAX_BYTES);

        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        String lower = name.toLowerCase(Locale.ROOT);
        boolean pdf = lower.endsWith(".pdf");
        if (!pdf && !lower.endsWith(".txt")) {
            throw new RequestValidationException("Only PDF and TXT files are allowed.");
        }
        String mime = file.getContentType();
        if (mime != null && !mime.isBlank()) {
            mime = mime.split(";", 2)[0].trim();
            if (!mime.equalsIgnoreCase("application/octet-stream")
                    && !mime.equalsIgnoreCase(pdf ? "application/pdf" : "text/plain")) {
                throw new RequestValidationException("The file type does not match its extension.");
            }
        }
        String displayTitle = (title == null || title.isBlank() ? name : title).strip();
        if (displayTitle.isBlank() || displayTitle.length() > 255) {
            throw new RequestValidationException("Title must be between 1 and 255 characters.");
        }

        byte[] bytes;
        try (InputStream input = file.getInputStream()) {
            bytes = input.readNBytes(MAX_BYTES + 1);
        } catch (IOException e) {
            throw new RequestValidationException("The uploaded file could not be read.");
        }
        if (bytes.length == 0) throw new RequestValidationException("The file is empty.");
        if (bytes.length > MAX_BYTES) throw new MaxUploadSizeExceededException(MAX_BYTES);

        List<String> pages = pdf ? readPdf(bytes) : List.of(readText(bytes));
        boolean readable = pages.stream().flatMapToInt(String::codePoints).anyMatch(c ->
                !Character.isWhitespace(c) && !Character.isSpaceChar(c) && !Character.isISOControl(c)
                        && Character.getType(c) != Character.FORMAT && c != 0xfffd);
        if (!readable) throw new RequestValidationException("The file has no readable text.");
        return new MaterialUpload(displayTitle, pdf ? "pdf" : "txt", bytes, pages);
    }

    private static String readText(byte[] bytes) {
        var output = new LimitedText();
        // A decoder reports malformed UTF-8 instead of silently indexing replacement characters.
        try (var reader = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8.newDecoder())) {
            reader.transferTo(output);
        } catch (IOException e) {
            throw new RequestValidationException("TXT files must contain valid UTF-8 text.");
        }
        String text = output.take();
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        if (text.stripLeading().startsWith("%PDF-") || text.chars().anyMatch(c ->
                Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t' && c != '\f')) {
            throw new RequestValidationException("The file does not contain plain text.");
        }
        return text;
    }

    private static List<String> readPdf(byte[] bytes) {
        if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new RequestValidationException("The file is not a valid PDF.");
        }
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            int count = doc.getNumberOfPages();
            if (count < 1 || count > MAX_PAGES) {
                throw new RequestValidationException("PDF files must contain 1 to 2,000 pages.");
            }
            if (!doc.getCurrentAccessPermission().canExtractContent()) {
                throw new RequestValidationException("This PDF does not allow text extraction.");
            }
            // One traversal. Pages without content streams still occupy their original positions.
            List<String> pages = new ArrayList<>(Collections.nCopies(count, ""));
            var text = new LimitedText();
            var stripper = new PDFTextStripper() {
                private int positions;
                private int operators;

                @Override
                protected void processOperator(Operator operator, List<COSBase> operands) throws IOException {
                    if (++operators > MAX_OPERATORS) throw new RequestValidationException("This PDF is too complex.");
                    super.processOperator(operator, operands);
                }

                @Override
                protected void processTextPosition(TextPosition position) {
                    // PDFBox collects positions for a page before writing any extracted text.
                    if (++positions > MAX_CHARS) throw new RequestValidationException("This PDF is too complex.");
                    super.processTextPosition(position);
                }

                @Override
                protected void endPage(PDPage page) throws IOException {
                    super.endPage(page);
                    pages.set(getCurrentPageNo() - 1, text.take());
                }
            };
            stripper.writeText(doc, text);
            return pages;
        } catch (RequestValidationException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new RequestValidationException("The PDF could not be read. It may be damaged or password protected.");
        }
    }

    // The remaining character budget is shared by all pages and includes extracted separators.
    private static final class LimitedText extends Writer {
        private final StringBuilder page = new StringBuilder();
        private int remaining = MAX_CHARS;

        @Override
        public void write(char[] chars, int offset, int length) {
            if (length > remaining) {
                throw new RequestValidationException("The text in the file is too long (maximum 1,000,000 characters).");
            }
            remaining -= length;
            page.append(chars, offset, length);
        }

        String take() {
            String result = page.toString();
            page.setLength(0);
            return result;
        }

        @Override public void flush() {}
        @Override public void close() {}
    }
}
