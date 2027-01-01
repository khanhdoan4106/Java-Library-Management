package main.web;

import main.model.Ebook;
import main.model.PrintedBook;
import main.service.Library;

import java.util.Collection;
import java.util.function.Function;
import java.util.stream.Collectors;

// Ghi dữ liệu thư viện thành JSON, cùng dạng với bản lưu trong trình duyệt của docs/index.html
final class Json {
    private Json() {
    }

    static String state(Library lib) {
        return object(
                "today", text(lib.getToday()),
                "books", array(lib.getBooks(), b -> b instanceof PrintedBook p
                        ? object("t", text("p"), "id", text(p.getId()), "title", text(p.getTitle()),
                                "author", text(p.getAuthor()), "shelf", p.getShelfNumber(), "copies", p.getTotalCopies())
                        : object("t", text("e"), "id", text(b.getId()), "title", text(b.getTitle()),
                                "author", text(b.getAuthor()), "link", text(((Ebook) b).getDownloadLink()))),
                "users", array(lib.getUsers(), u -> object("id", text(u.getId()), "name", text(u.getName()))),
                "records", array(lib.getRecords(), r -> object("u", text(r.getUser().getId()), "b", text(r.getBook().getId()),
                        "title", text(r.getBook().getTitle()), "author", text(r.getBook().getAuthor()),
                        "bd", text(r.getBorrowDate()), "dd", text(r.getDueDate()), "rd", text(r.getReturnDate()),
                        "n", r.getRenewals())),
                "holds", array(lib.getReservations(), r -> object("u", text(r.getUser().getId()), "b", text(r.getBook().getId()),
                        "d", text(r.getReservedDate()), "h", text(r.getHoldUntil()))));
    }

    static <T> String array(Collection<T> items, Function<T, String> toJson) {
        return items.stream().map(toJson).collect(Collectors.joining(",", "[", "]"));
    }

    static String text(Object value) {
        if (value == null) return "null";
        StringBuilder out = new StringBuilder("\"");
        for (char ch : value.toString().toCharArray()) {
            if (ch == '"' || ch == '\\') out.append('\\').append(ch);
            else if (ch < 0x20) out.append(String.format("\\u%04x", (int) ch));
            else out.append(ch);
        }
        return out.append('"').toString();
    }

    private static String object(Object... pairs) {
        StringBuilder out = new StringBuilder("{");
        for (int i = 0; i < pairs.length; i += 2) {
            if (i > 0) out.append(',');
            out.append('"').append(pairs[i]).append("\":").append(pairs[i + 1]);
        }
        return out.append('}').toString();
    }
}
