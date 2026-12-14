package utility;

import java.util.List;
import java.util.stream.Collectors;

/** Generic class: one page of any kind of item. Built with the stream operations skip() and limit(). */
public class Page<T> {
    private final List<T> items;
    private final int page, size, totalItems, totalPages;

    private Page(List<T> items, int page, int size, int totalItems, int totalPages) {
        this.items = items;
        this.page = page;
        this.size = size;
        this.totalItems = totalItems;
        this.totalPages = totalPages;
    }

    /** Generic method: the type T is inferred from the list that is passed in. */
    public static <T> Page<T> of(List<T> all, int page, int size) {
        int safeSize = Math.max(1, size);
        int totalPages = Math.max(1, (all.size() + safeSize - 1) / safeSize);
        int safePage = Math.min(Math.max(1, page), totalPages);
        List<T> slice = all.stream()
            .skip((long) (safePage - 1) * safeSize)      // jump over the earlier pages
            .limit(safeSize)                              // keep one page only
            .collect(Collectors.toList());
        return new Page<>(slice, safePage, safeSize, all.size(), totalPages);
    }

    public List<T> getItems() { return items; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public int getTotalItems() { return totalItems; }
    public int getTotalPages() { return totalPages; }
}
