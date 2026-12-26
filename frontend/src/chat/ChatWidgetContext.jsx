import { createContext, useContext } from "react";

export const ChatWidgetContext = createContext(null);

export function useChatWidget() {
  const context = useContext(ChatWidgetContext);
  if (!context) {
    throw new Error("useChatWidget must be used inside CustomerLayout");
  }
  return context;
}
