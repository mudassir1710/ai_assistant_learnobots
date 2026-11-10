
import { useEffect, useState } from "react";
import "./App.css";

function App() {
  const [message, setMessage] = useState(
    "Connecting to backend..."
  );

  useEffect(() => {
    fetch("http://localhost:8080/api/health")
      .then((response) => {
        if (!response.ok) {
          throw new Error("Backend request failed");
        }
        return response.json();
      })
      .then((data) => {
        setMessage(data.message);
      })
      .catch(() => {
        setMessage("Backend connection failed");
      });
  }, []);

  return (
    <div className="app">
      <h1>🤖 LearnOBots AI Learning Assistant</h1>

      <p>Welcome to your AI-powered learning platform.</p>

      <div className="status-box">
        <h2>Backend Connection Status</h2>
        <p>{message}</p>
      </div>
    </div>
  );
}

export default App;
