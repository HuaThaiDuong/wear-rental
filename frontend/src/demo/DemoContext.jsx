// Dữ liệu GIẢ cho demo, Iter2/3 sẽ thay bằng API thật.
import { createContext, useContext, useState } from "react";
import { POPULAR_PRODUCTS } from "../data/products.js";

const categoryFor = (name) =>
  name.startsWith("Váy cưới")
    ? "Váy cưới"
    : name.startsWith("Vest")
    ? "Vest"
    : name.startsWith("Áo dài")
    ? "Áo dài"
    : "Dạ hội";

const initialStock = POPULAR_PRODUCTS.map((product) => ({
  ...product,
  status: "available",
  category: categoryFor(product.name),
}));

export const today = () => new Date().toISOString().slice(0, 10);

const DemoContext = createContext(null);

export function DemoProvider({ children }) {
  const [items, setItems] = useState(initialStock);
  const [orders, setOrders] = useState([]);
  const [query, setQuery] = useState("");
  const [category, setCategory] = useState("Tất cả");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [toast, setToast] = useState("");

  const notify = (message) => {
    setToast(message);
    window.setTimeout(() => setToast(""), 2300);
  };

  const setOrderStatus = (id, status) =>
    setOrders((all) =>
      all.map((order) => (order.id === id ? { ...order, status } : order))
    );

  return (
    <DemoContext.Provider
      value={{
        items,
        setItems,
        orders,
        setOrders,
        query,
        setQuery,
        category,
        setCategory,
        from,
        setFrom,
        to,
        setTo,
        notify,
        setOrderStatus,
      }}
    >
      {children}
      {toast && <div className="flow-toast" role="status">{toast}</div>}
    </DemoContext.Provider>
  );
}

export function useDemo() {
  return useContext(DemoContext);
}
