import { createContext, useContext } from "react";

// { open, product, openChat(product?), closeChat(), clearProduct(), unread, refreshUnread() }, do CustomerLayout cấp
export const ChatWidgetContext = createContext(null);

export function useChatWidget() {
  const context = useContext(ChatWidgetContext);
  if (!context) {
    throw new Error("useChatWidget must be used inside CustomerLayout");
  }
  return context;
}
