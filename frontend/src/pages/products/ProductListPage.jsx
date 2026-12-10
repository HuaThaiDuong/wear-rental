import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import Icon from "../../components/Icon.jsx";
import Pagination from "../../components/Pagination.jsx";
import ProductCard from "../../components/ProductCard.jsx";
import ActiveFilters from "../../components/products/ActiveFilters.jsx";
import FilterDrawer from "../../components/products/FilterDrawer.jsx";
import FilterSidebar from "../../components/products/FilterSidebar.jsx";
import SortBar from "../../components/products/SortBar.jsx";
import {
  LIMIT,
  applyPatch,
  countActive,
  filtersToSearch,
  readFilters,
} from "../../utils/productFilters.js";
import "../../styles/products.css";

// Dữ liệu giả theo đúng shape API (api-contract-products.md mục 2 & 3.1). Xóa khi nối API thật.
const MOCK_CATEGORIES = [
  { id: 1, name: "Váy cưới", slug: "vay-cuoi", description: "Đuôi cá · Xòe công chúa · Váy đi bàn", iconUrl: null },
  { id: 2, name: "Vest & suit", slug: "vest-suit", description: "Vest 6 cúc · Kẻ sọc & caro · Tuxedo", iconUrl: null },
  { id: 3, name: "Áo dài", slug: "ao-dai", description: "Truyền thống · Cách tân · Áo dài bầu", iconUrl: null },
  { id: 4, name: "Dạ hội", slug: "da-hoi", description: "Đuôi cá · Ren · Kim sa · Satin", iconUrl: null },
  { id: 5, name: "Cosplay", slug: "cosplay", description: "Cổ trang · Anime · Halloween", iconUrl: null },
  { id: 6, name: "Trẻ em", slug: "tre-em", description: "Vest bé trai · Áo dài bé gái · Váy công chúa", iconUrl: null },
  { id: 7, name: "Phụ kiện", slug: "phu-kien", description: "Vương miện · Khăn voan · Nơ cổ · Hoa cầm tay", iconUrl: null },
  { id: 8, name: "Combo", slug: "combo", description: "Cô dâu & chú rể · Mẹ & bé · Phù dâu", iconUrl: null },
];

const MOCK_OCCASIONS = [
  { id: 1, name: "Đám cưới", slug: "dam-cuoi", description: "Cô dâu, chú rể, phù dâu, khách mời" },
  { id: 2, name: "Ăn hỏi & dạm ngõ", slug: "an-hoi", description: "Lễ ăn hỏi, dạm ngõ, lễ gia tiên" },
  { id: 3, name: "Chụp ảnh & kỷ yếu", slug: "chup-anh", description: "Chụp ngoại cảnh, kỷ yếu, tốt nghiệp" },
  { id: 4, name: "Tiệc & dạ hội", slug: "tiec-da-hoi", description: "Prom, gala, tiệc công ty" },
  { id: 5, name: "Lễ, Tết & truyền thống", slug: "le-tet", description: "Tết, lễ chùa, sự kiện văn hóa" },
  { id: 6, name: "Lễ hội & hóa trang", slug: "hoa-trang", description: "Halloween, cosplay, lễ hội" },
  { id: 7, name: "Biểu diễn & sân khấu", slug: "bieu-dien", description: "Văn nghệ, sân khấu, MC" },
  { id: 8, name: "Công sở & sự kiện", slug: "cong-so", description: "Phỏng vấn, hội nghị, sự kiện" },
];

const MOCK_PRODUCTS = [
  { id: 1, slug: "vay-cuoi-duoi-ca-satin-tre-vai", name: "Váy cưới đuôi cá satin trễ vai kèm voan dài", size: "S–L", deposit: 5000000, price: 1200000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/vay-cuoi-duoi-ca-satin-tre-vai-1.webp", categorySlug: "vay-cuoi", occasionSlugs: ["dam-cuoi", "chup-anh"], availableSizes: ["S", "M"], allSizes: ["S", "M", "L"], rentCount: 88, createdAt: "2026-11-28" },
  { id: 2, slug: "vay-cuoi-xoe-cong-chua-tulle", name: "Váy cưới xòe công chúa tulle đính hoa 3D", size: "S–XL", deposit: 6000000, price: 1500000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 3, availability: "Còn 3 bộ", image: "/images/products/vay-cuoi-xoe-cong-chua-tulle-1.webp", categorySlug: "vay-cuoi", occasionSlugs: ["dam-cuoi", "chup-anh"], availableSizes: ["S", "M", "L"], allSizes: ["S", "M", "L", "XL"], rentCount: 156, createdAt: "2026-12-01" },
  { id: 3, slug: "vay-di-ban-tulle-tre-vai", name: "Váy đi bàn tulle trễ vai dáng midi", size: "S–L", deposit: 1500000, price: 450000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 0, availability: "Tạm hết", image: "/images/products/vay-di-ban-tulle-tre-vai-1.webp", categorySlug: "vay-cuoi", occasionSlugs: ["dam-cuoi", "an-hoi", "chup-anh"], availableSizes: [], allSizes: ["S", "M", "L"], rentCount: 70, createdAt: "2026-11-20" },
  { id: 4, slug: "vest-nam-6-cuc-dang-om", name: "Vest nam 6 cúc dáng ôm", size: "S–XL", deposit: 1500000, price: 300000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 8, availability: "Còn 8 bộ", image: "/images/products/vest-nam-6-cuc-dang-om-1.webp", categorySlug: "vest-suit", occasionSlugs: ["dam-cuoi", "cong-so"], availableSizes: ["S", "M", "L"], allSizes: ["S", "M", "L", "XL"], rentCount: 142, createdAt: "2026-12-04" },
  { id: 5, slug: "vest-nam-ke-soc-caro", name: "Vest nam kẻ sọc & caro 6 cúc", size: "M–XL", deposit: 1200000, price: 270000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 4, availability: "Còn 4 bộ", image: "/images/products/vest-nam-ke-soc-caro-1.webp", categorySlug: "vest-suit", occasionSlugs: ["dam-cuoi", "cong-so"], availableSizes: ["M", "L", "XL"], allSizes: ["M", "L", "XL"], rentCount: 80, createdAt: "2026-11-25" },
  { id: 6, slug: "ao-dai-lua-hong-choang-cape", name: "Áo dài lụa hồng phấn choàng cape", size: "S–L", deposit: 800000, price: 220000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 3, availability: "Còn 3 bộ", image: "/images/products/ao-dai-lua-hong-choang-cape-1.webp", categorySlug: "ao-dai", occasionSlugs: ["an-hoi", "le-tet", "chup-anh"], availableSizes: ["S", "M", "L"], allSizes: ["S", "M", "L"], rentCount: 131, createdAt: "2026-12-05" },
  { id: 7, slug: "ao-dai-cach-tan-do-do-theu-hoa", name: "Áo dài cách tân đỏ đô thêu hoa", size: "S–L", deposit: 600000, price: 180000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/ao-dai-cach-tan-do-do-theu-hoa-1.webp", categorySlug: "ao-dai", occasionSlugs: ["an-hoi", "le-tet", "chup-anh"], availableSizes: ["S", "M"], allSizes: ["S", "M", "L"], rentCount: 64, createdAt: "2026-11-29" },
  { id: 8, slug: "ao-dai-trang-truyen-thong", name: "Áo dài trắng truyền thống trơn", size: "XS–L", deposit: 400000, price: 120000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 4, availability: "Còn 4 bộ", image: "/images/products/ao-dai-trang-truyen-thong-1.webp", categorySlug: "ao-dai", occasionSlugs: ["an-hoi", "le-tet", "chup-anh"], availableSizes: ["XS", "S", "M", "L"], allSizes: ["XS", "S", "M", "L"], rentCount: 85, createdAt: "2026-12-02" },
  { id: 9, slug: "ao-dai-bau-hong-dao-tay-loe", name: "Áo dài bầu hồng đào tay loe ren", size: "M–XL", deposit: 700000, price: 200000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/ao-dai-bau-hong-dao-tay-loe-1.webp", categorySlug: "ao-dai", occasionSlugs: ["an-hoi", "le-tet", "chup-anh"], availableSizes: ["M", "L"], allSizes: ["M", "L", "XL"], rentCount: 55, createdAt: "2026-11-22" },
  { id: 10, slug: "ao-dai-lua-to-tron", name: "Áo dài lụa tơ trơn 3 màu", size: "S–L", deposit: 600000, price: 180000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 4, availability: "Còn 4 bộ", image: "/images/products/ao-dai-lua-to-tron-1.webp", categorySlug: "ao-dai", occasionSlugs: ["an-hoi", "le-tet", "chup-anh"], availableSizes: ["S", "M", "L"], allSizes: ["S", "M", "L"], rentCount: 74, createdAt: "2026-12-03" },
  { id: 11, slug: "dam-da-hoi-den-co-yem-duoi-ca", name: "Đầm dạ hội đen cổ yếm đuôi cá", size: "S–M", deposit: 2000000, price: 450000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 0, availability: "Tạm hết", image: "/images/products/dam-da-hoi-den-co-yem-duoi-ca-1.webp", categorySlug: "da-hoi", occasionSlugs: ["tiec-da-hoi", "bieu-dien"], availableSizes: [], allSizes: ["S", "M"], rentCount: 118, createdAt: "2026-11-26" },
  { id: 12, slug: "dam-da-hoi-ren-kem-choang-cape", name: "Đầm dạ hội ren kem choàng cape", size: "S–L", deposit: 2500000, price: 550000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/dam-da-hoi-ren-kem-choang-cape-1.webp", categorySlug: "da-hoi", occasionSlugs: ["tiec-da-hoi", "bieu-dien"], availableSizes: ["S", "M"], allSizes: ["S", "M", "L"], rentCount: 77, createdAt: "2026-12-06" },
  { id: 13, slug: "dam-da-hoi-tulle-xanh-pastel", name: "Đầm dạ hội tulle xanh pastel choàng voan", size: "S–L", deposit: 2000000, price: 500000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/dam-da-hoi-tulle-xanh-pastel-1.webp", categorySlug: "da-hoi", occasionSlugs: ["tiec-da-hoi", "bieu-dien"], availableSizes: ["S", "L"], allSizes: ["S", "M", "L"], rentCount: 58, createdAt: "2026-11-21" },
  { id: 14, slug: "han-phuc-co-trang-do-trang", name: "Hán phục cổ trang đỏ trắng tay rộng", size: "S–L", deposit: 700000, price: 200000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 3, availability: "Còn 3 bộ", image: "/images/products/han-phuc-co-trang-do-trang-1.webp", categorySlug: "cosplay", occasionSlugs: ["hoa-trang", "chup-anh"], availableSizes: ["S", "M", "L"], allSizes: ["S", "M", "L"], rentCount: 92, createdAt: "2026-12-02" },
  { id: 15, slug: "hoa-trang-halloween-bong-ma", name: "Bộ hóa trang Halloween bóng ma bộ xương", size: "Free size", deposit: 300000, price: 120000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/hoa-trang-halloween-bong-ma-1.webp", categorySlug: "cosplay", occasionSlugs: ["hoa-trang", "chup-anh"], availableSizes: ["FREE"], allSizes: ["FREE"], rentCount: 50, createdAt: "2026-11-18" },
  { id: 16, slug: "vest-be-trai-no-co", name: "Vest bé trai kèm nơ cổ 3 màu", size: "S–L", deposit: 500000, price: 150000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 4, availability: "Còn 4 bộ", image: "/images/products/vest-be-trai-no-co-1.webp", categorySlug: "tre-em", occasionSlugs: ["dam-cuoi", "le-tet"], availableSizes: ["S", "M", "L"], allSizes: ["S", "M", "L"], rentCount: 83, createdAt: "2026-12-01" },
  { id: 17, slug: "ao-dai-be-gai-voan-do", name: "Áo dài bé gái voan đỏ", size: "XS–M", deposit: 300000, price: 100000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 3, availability: "Còn 3 bộ", image: "/images/products/ao-dai-be-gai-voan-do-1.webp", categorySlug: "tre-em", occasionSlugs: ["dam-cuoi", "le-tet"], availableSizes: ["XS", "S", "M"], allSizes: ["XS", "S", "M"], rentCount: 109, createdAt: "2026-12-07" },
  { id: 18, slug: "vay-cong-chua-be-gai-do", name: "Váy công chúa bé gái đỏ choàng cape", size: "XS–S", deposit: 400000, price: 130000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 0, availability: "Tạm hết", image: "/images/products/vay-cong-chua-be-gai-do-1.webp", categorySlug: "tre-em", occasionSlugs: ["dam-cuoi", "le-tet"], availableSizes: [], allSizes: ["XS", "S"], rentCount: 52, createdAt: "2026-11-19" },
  { id: 19, slug: "vuong-mien-co-dau-dinh-da", name: "Vương miện cô dâu đính đá", size: "Free size", deposit: 800000, price: 150000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/vuong-mien-co-dau-dinh-da-1.webp", categorySlug: "phu-kien", occasionSlugs: ["dam-cuoi"], availableSizes: ["FREE"], allSizes: ["FREE"], rentCount: 61, createdAt: "2026-11-23" },
  { id: 20, slug: "khan-voan-co-dau-vien-ren", name: "Khăn voan cô dâu viền ren dài", size: "Free size", deposit: 500000, price: 100000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/khan-voan-co-dau-vien-ren-1.webp", categorySlug: "phu-kien", occasionSlugs: ["dam-cuoi"], availableSizes: ["FREE"], allSizes: ["FREE"], rentCount: 96, createdAt: "2026-12-05" },
  { id: 21, slug: "no-co-den-ban-lon", name: "Nơ cổ đen bản lớn", size: "Free size", deposit: 100000, price: 30000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 3, availability: "Còn 3 bộ", image: "/images/products/no-co-den-ban-lon-1.webp", categorySlug: "phu-kien", occasionSlugs: ["dam-cuoi"], availableSizes: ["FREE"], allSizes: ["FREE"], rentCount: 46, createdAt: "2026-11-16" },
  { id: 22, slug: "co-ren-choang-vai-tua-ngoc", name: "Cổ ren choàng vai đính tua ngọc", size: "Free size", deposit: 300000, price: 80000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 1, availability: "Còn 1 bộ", image: "/images/products/co-ren-choang-vai-tua-ngoc-1.webp", categorySlug: "phu-kien", occasionSlugs: ["dam-cuoi"], availableSizes: ["FREE"], allSizes: ["FREE"], rentCount: 44, createdAt: "2026-11-17" },
  { id: 23, slug: "combo-cuoi-co-dau-chu-re", name: "Combo cưới cô dâu & chú rể (váy xòe + vest đen + voan)", size: "M–L", deposit: 7000000, price: 2000000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/combo-cuoi-co-dau-chu-re-1.webp", categorySlug: "combo", occasionSlugs: ["dam-cuoi"], availableSizes: ["M", "L"], allSizes: ["M", "L"], rentCount: 101, createdAt: "2026-12-08" },
  { id: 24, slug: "combo-ao-dai-tet-me-be", name: "Combo áo dài Tết mẹ & bé", size: "S–M", deposit: 900000, price: 250000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/combo-ao-dai-tet-me-be-1.webp", categorySlug: "combo", occasionSlugs: ["dam-cuoi", "le-tet"], availableSizes: ["S", "M"], allSizes: ["S", "M"], rentCount: 67, createdAt: "2026-12-06" },
  { id: 25, slug: "combo-vest-bo-be-trai-navy", name: "Combo vest bố & bé trai xanh navy", size: "M–L", deposit: 1500000, price: 400000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/combo-vest-bo-be-trai-navy-1.webp", categorySlug: "combo", occasionSlugs: ["dam-cuoi"], availableSizes: ["M", "L"], allSizes: ["M", "L"], rentCount: 48, createdAt: "2026-11-24" },
  { id: 26, slug: "combo-da-hoi-ren-vuong-mien", name: "Combo đầm dạ hội ren kem + vương miện", size: "S–M", deposit: 3000000, price: 650000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/combo-da-hoi-ren-vuong-mien-1.webp", categorySlug: "combo", occasionSlugs: ["dam-cuoi", "tiec-da-hoi"], availableSizes: ["S", "M"], allSizes: ["S", "M"], rentCount: 42, createdAt: "2026-11-27" },
  { id: 27, slug: "ao-dai-cuoi-do-theu-phuong", name: "Áo dài cưới đỏ thêu phượng", size: "S–M", deposit: 1200000, price: 350000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/ao-dai-cuoi-do-theu-phuong-1.webp", categorySlug: "ao-dai", occasionSlugs: ["dam-cuoi", "an-hoi", "le-tet", "chup-anh"], availableSizes: ["S", "M"], allSizes: ["S", "M"], rentCount: 34, createdAt: "2026-12-09" },
  { id: 28, slug: "vest-tuxedo-den-co-bong", name: "Vest tuxedo đen cổ bóng chú rể", size: "M–XL", deposit: 1500000, price: 350000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/vest-tuxedo-den-co-bong-1.webp", categorySlug: "vest-suit", occasionSlugs: ["dam-cuoi", "tiec-da-hoi", "cong-so"], availableSizes: ["M", "L"], allSizes: ["M", "L", "XL"], rentCount: 36, createdAt: "2026-12-09" },
  { id: 29, slug: "cosplay-anime-kimono-hoa-anh-dao", name: "Cosplay anime kimono hoa anh đào", size: "S–M", deposit: 600000, price: 200000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 2, availability: "Còn 2 bộ", image: "/images/products/cosplay-anime-kimono-hoa-anh-dao-1.webp", categorySlug: "cosplay", occasionSlugs: ["hoa-trang", "chup-anh"], availableSizes: ["S", "M"], allSizes: ["S", "M"], rentCount: 24, createdAt: "2026-12-10" },
  { id: 30, slug: "dam-da-hoi-kim-sa-anh-bac", name: "Đầm dạ hội kim sa ánh bạc", size: "S–M", deposit: 2500000, price: 600000, rentalPlan: "Thuê theo ngày", discountPercent: 0, availableCount: 1, availability: "Còn 1 bộ", image: "/images/products/dam-da-hoi-kim-sa-anh-bac-1.webp", categorySlug: "da-hoi", occasionSlugs: ["tiec-da-hoi", "bieu-dien"], availableSizes: ["S"], allSizes: ["S", "M"], rentCount: 27, createdAt: "2026-12-10" },
];

function unaccentLower(text) {
  return String(text ?? "")
    .normalize("NFD")
    .replace(/\p{M}/gu, "")
    .replace(/[đĐ]/g, "d")
    .toLowerCase();
}

function queryMockProducts(filters) {
  if (filters.category && !MOCK_CATEGORIES.some((c) => c.slug === filters.category)) {
    return { ok: false, status: 404, message: "Không tìm thấy danh mục" };
  }
  if (filters.occasion && !MOCK_OCCASIONS.some((o) => o.slug === filters.occasion)) {
    return { ok: false, status: 404, message: "Không tìm thấy dịp sử dụng" };
  }

  let list = [...MOCK_PRODUCTS];

  if (filters.category) {
    list = list.filter((p) => p.categorySlug === filters.category);
  }
  if (filters.occasion) {
    list = list.filter((p) => p.occasionSlugs.includes(filters.occasion));
  }
  if (filters.sizes.length > 0) {
    list = list.filter((p) => {
      const pool = filters.available ? p.availableSizes : p.allSizes;
      return filters.sizes.some((sz) => pool.includes(sz));
    });
  } else if (filters.available) {
    list = list.filter((p) => p.availableCount > 0);
  }
  if (filters.minPrice != null) {
    list = list.filter((p) => p.price >= filters.minPrice);
  }
  if (filters.maxPrice != null) {
    list = list.filter((p) => p.price <= filters.maxPrice);
  }
  if (filters.q) {
    const needle = unaccentLower(filters.q);
    list = list.filter((p) => unaccentLower(p.name).includes(needle));
  }

  list.sort((a, b) => {
    if (filters.sort === "newest") {
      return b.createdAt.localeCompare(a.createdAt) || a.id - b.id;
    }
    if (filters.sort === "price_asc") {
      return a.price - b.price || a.id - b.id;
    }
    if (filters.sort === "price_desc") {
      return b.price - a.price || a.id - b.id;
    }
    return b.rentCount - a.rentCount || a.id - b.id;
  });

  const totalItems = list.length;
  const totalPages = totalItems === 0 ? 0 : Math.ceil(totalItems / LIMIT);
  const start = (filters.page - 1) * LIMIT;
  const items = list.slice(start, start + LIMIT);

  return {
    ok: true,
    data: { items, page: filters.page, limit: LIMIT, totalItems, totalPages },
  };
}

export default function ProductListPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = readFilters(searchParams);

  const [searchText, setSearchText] = useState(filters.q);
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const listTopRef = useRef(null);

  useEffect(() => {
    setSearchText(filters.q);
  }, [filters.q]);

  const update = (patch) => {
    setSearchParams(filtersToSearch(applyPatch(filters, patch)));
  };

  const handlePageChange = (page) => {
    update({ page });
    listTopRef.current?.scrollIntoView({ behavior: "smooth", block: "start" });
  };

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);

    const timer = setTimeout(() => {
      if (cancelled) return;
      const res = queryMockProducts(filters);
      if (!res.ok) {
        setResult(null);
        setError({ status: res.status, message: res.message });
      } else {
        setResult(res.data);
        setError(null);
      }
      setLoading(false);
    }, 60);

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [searchParams]);

  const handleSearchSubmit = (event) => {
    event.preventDefault();
    update({ q: searchText.trim().slice(0, 100) });
  };

  const activeCategory = MOCK_CATEGORIES.find((c) => c.slug === filters.category);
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
          onClick={() => setSearchParams(new URLSearchParams(searchParams))}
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
          onClick={() => setSearchParams({})}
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
            <ProductCard key={product.id} product={product} />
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
            categories={MOCK_CATEGORIES}
            occasions={MOCK_OCCASIONS}
            onChange={update}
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
            categories={MOCK_CATEGORIES}
            occasions={MOCK_OCCASIONS}
            onChange={update}
            onClearAll={() => setSearchParams({})}
          />

          {body}
        </div>
      </div>
    </main>
  );
}
