import HeroCarousel from "../components/home/HeroCarousel.jsx";
import SearchForm from "../components/SearchForm.jsx";
import PromoCards from "../components/PromoCards.jsx";
import PopularProducts from "../components/PopularProducts.jsx";
import Steps from "../components/Steps.jsx";
import { heroBanners } from "../data/banners.js";
import "./HomePage.css";

export default function HomePage() {
  return (
    <main className="home">
      <HeroCarousel banners={heroBanners} />

      <section>
        <h1 className="home__title">Hôm nay bạn cần mặc gì?</h1>
        <SearchForm />
      </section>

      <PromoCards />
      <PopularProducts />
      <Steps />
    </main>
  );
}
