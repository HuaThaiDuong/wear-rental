import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import Pagination from "../../components/Pagination.jsx";
import ProductCard from "../../components/ProductCard.jsx";
import ActiveFilters from "../../components/products/ActiveFilters.jsx";
import FilterDrawer from "../../components/products/FilterDrawer.jsx";
import FilterSidebar from "../../components/products/FilterSidebar.jsx";
import SortBar from "../../components/products/SortBar.jsx";
import { api } from "../../api/client.js";
import { formatDateShort, readDate } from "../../utils/dates.js";
import {
  applyPatch,
  countActive,
  filtersToSearch,
  readFilters,
  toApiQuery,
} from "../../utils/productFilters.js";
import { toQuery } from "../../utils/query.js";
import "../../styles/products.css";

// "10/01 – 12/01"; chỉ có một ngày thì ghi rõ ngày nào
function datesText({ start, end }) {
  if (start && end) return `${formatDateShort(start)} – ${formatDateShort(end)}`;
  return start ? `ngày nhận ${formatDateShort(start)}` : `ngày trả ${formatDateShort(end)}`;
}

export default function ProductListPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = readFilters(searchParams);
  // Ngày mang theo từ ô tìm trang chủ, không phải bộ lọc: API chưa lọc theo ngày, chỉ chuyển tiếp sang trang chi tiết
  const dates = { start: readDate(searchParams.get("start")), end: readDate(searchParams.get("end")) };
  if (dates.start && dates.end < dates.start) dates.end = null;
  const hasDates = Boolean(dates.start || dates.end);
  // "Còn sẵn" tính theo hiện tại, không theo ngày đang tìm: có ngày thì bỏ lọc này, gỡ luôn khỏi URL
  if (hasDates) filters.available = false;
  const staleAvailable = hasDates && searchParams.has("available");

  const [searchText, setSearchText] = useState(filters.q);
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [categories, setCategories] = useState([]);
  const [occasions, setOccasions] = useState([]);
  const listTopRef = useRef(null);
  const apiQuery = toApiQuery(filters);

  // Lỗi thì giữ [] → FilterSidebar ẩn nhóm đó, trang vẫn chạy
  useEffect(() => {
    let cancelled = false;
    const load = (path, set) =>
      api.get(path)
        .then((data) => { if (!cancelled) set(data ?? []); })
        .catch(console.warn);
    load("/categories", setCategories);
    load("/occasions", setOccasions);
    return () => { cancelled = true; };
  }, []);

  useEffect(() => {
    setSearchText(filters.q);
  }, [filters.q]);

  const update = (patch) => {
    setSearchParams(filtersToSearch({ ...applyPatch(filters, patch), ...dates }));
  };
  // Ngày có nút × riêng nên xóa bộ lọc không đụng tới
  const clearFilters = () => setSearchParams(toQuery(dates));
  const clearDates = () => setSearchParams(filtersToSearch(filters));

  useEffect(() => {
    if (staleAvailable) setSearchParams(filtersToSearch({ ...filters, ...dates }), { replace: true });
  }, [staleAvailable]);

  const handlePageChange = (page) => {
    update({ page });
    listTopRef.current?.scrollIntoView({ behavior: "smooth", block: "start" });
  };

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    api.get("/products/search" + apiQuery)
      .then((data) => { if (!cancelled) setResult(data); })
      .catch((err) => {
        if (cancelled) return;
        setResult(null);
        setError(err);
      })
      .finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [apiQuery, reloadKey]);

  const handleSearchSubmit = (event) => {
    event.preventDefault();
    update({ q: searchText.trim().slice(0, 100) });
  };

  const activeCategory = categories.find((c) => c.slug === filters.category);
  const headingText = activeCategory ? activeCategory.name : "Tất cả trang phục";
  const totalItems = result?.totalItems ?? 0;
  const items = result?.items ?? [];
  const totalPages = result?.totalPages ?? 0;

  let body;
  if (loading && result === null && !error) {
    body = <p className="status-text">Đang tải sản phẩm...</p>;
  } else if (error?.status === 404) {
    body = (
      <div className="products-state">
        <h2>{error.message}</h2>
        <p>Liên kết bộ lọc không còn tồn tại hoặc đã thay đổi.</p>
        <Link className="products-state__btn" to="/products">
          Xem tất cả sản phẩm
        </Link>
      </div>
    );
  } else if (error) {
    body = (
      <div className="products-state">
        <h2>Không tải được sản phẩm</h2>
        <p>Không tải được sản phẩm. Vui lòng thử lại.</p>
        <button
          type="button"
          className="products-state__btn"
          onClick={() => setReloadKey((k) => k + 1)}
        >
          Thử lại
        </button>
      </div>
    );
  } else if (items.length === 0) {
    body = (
      <div className="products-state">
        <h2>Không có sản phẩm phù hợp</h2>
        <p>Hãy thử bỏ bớt điều kiện lọc hoặc tìm với từ khóa khác.</p>
        <button
          type="button"
          className="products-state__btn"
          onClick={clearFilters}
        >
          Xóa bộ lọc
        </button>
      </div>
    );
  } else {
    body = (
      <div className={`products-grid-wrap${loading ? " is-loading" : ""}`}>
        <div className="grid-4 products-grid">
          {items.map((product) => (
            <ProductCard key={product.id} product={product} linkParams={dates} hideStock={hasDates} />
          ))}
        </div>
        <Pagination
          page={filters.page}
          totalPages={totalPages}
          onChange={handlePageChange}
        />
      </div>
    );
  }

  return (
    <main className="container products-page">
      <div className="products-layout">
        <FilterDrawer activeCount={countActive(filters)} resultCount={totalItems}>
          <FilterSidebar
            filters={filters}
            categories={categories}
            occasions={occasions}
            onChange={update}
            hideAvailable={hasDates}
          />
        </FilterDrawer>

        <div className="products-main" ref={listTopRef}>
          <form className="products-search" role="search" onSubmit={handleSearchSubmit}>
            <input
              type="search"
              aria-label="Tìm kiếm trang phục"
              placeholder="Tìm tên váy cưới, vest, áo dài..."
              maxLength={100}
              value={searchText}
              onChange={(e) => setSearchText(e.target.value)}
            />
            <button type="submit">
              <Icon name="i-search" size={16} />
              Tìm
            </button>
          </form>

          <div className="products-head">
            <h1>{headingText}</h1>
            {!error && result !== null && (
              <span className="products-head__count">{totalItems} sản phẩm</span>
            )}
          </div>

          <SortBar
            value={filters.sort}
            onChange={(sort) => update({ sort })}
          />

          <ActiveFilters
            filters={filters}
            categories={categories}
            occasions={occasions}
            onChange={update}
            onClearAll={clearFilters}
          />

          {hasDates && (
            <p className="products-dates">
              Đang tìm cho <b>{datesText(dates)}</b>
              <button type="button" aria-label="Bỏ ngày" onClick={clearDates}>×</button>
              <small>Bấm vào trang phục để xem còn trống ngày này không</small>
            </p>
          )}

          {body}
        </div>
      </div>
    </main>
  );
}
