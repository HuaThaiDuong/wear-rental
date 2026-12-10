// toQuery({ category: "ao-dai", sizes: ["M", "L"], page: 1, q: "", available: false })
//   → "?category=ao-dai&sizes=M%2CL&page=1"
// Bỏ qua null, undefined, "", false, mảng rỗng. Mảng nối bằng dấu phẩy. Không có gì → "".
export function toQuery(params) {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value == null || value === "" || value === false) continue;
    if (Array.isArray(value)) {
      if (value.length > 0) search.set(key, value.join(","));
    } else {
      search.set(key, String(value));
    }
  }
  const query = search.toString();
  return query ? `?${query}` : "";
}
