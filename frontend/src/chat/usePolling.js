import { useCallback, useEffect, useRef } from "react";

// Gọi task ngay, rồi ms một lần khi tab đang hiện. Tab ẩn thì dừng hẳn, hiện lại thì gọi ngay.
// Lượt trước chưa xong thì không gọi lượt mới. task null thì không chạy; đổi task phải qua useCallback.
// task nhận active(): false nghĩa là đã rời trang hoặc đổi task, bỏ kết quả. task tự bắt lỗi của mình.
// Trả về refresh(): gọi thêm một lượt ngay, đang có lượt chạy dở thì chờ lượt đó xong.
export default function usePolling(task, ms) {
  const runRef = useRef(null);

  useEffect(() => {
    if (!task) return undefined;
    let stopped = false;
    let busy = false;
    let again = false;

    const run = async () => {
      if (stopped || busy || document.visibilityState !== "visible") return;
      busy = true;
      try {
        await task(() => !stopped);
      } finally {
        busy = false;
      }
      if (again) {
        again = false;
        run();
      }
    };
    runRef.current = () => {
      if (busy) again = true;
      else run();
    };

    run();
    const timer = setInterval(run, ms);
    document.addEventListener("visibilitychange", run);
    return () => {
      stopped = true;
      runRef.current = null;
      clearInterval(timer);
      document.removeEventListener("visibilitychange", run);
    };
  }, [task, ms]);

  return useCallback(() => runRef.current?.(), []);
}
