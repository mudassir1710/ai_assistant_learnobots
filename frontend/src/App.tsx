
import { useEffect, useState } from "react";
import "./App.css";

interface Course {
  id: number;
  title: string;
  description: string;
}

function App() {
  const [message, setMessage] = useState(
    "Connecting to backend..."
  );

  const [courses, setCourses] = useState<Course[]>([]);
  const [courseError, setCourseError] = useState("");

  useEffect(() => {
    fetch("http://localhost:8080/api/health")
      .then((response) => response.json())
      .then((data) => setMessage(data.message))
      .catch(() => setMessage("Backend connection failed"));

    fetch("http://localhost:8080/api/courses")
      .then((response) => {
        if (!response.ok) {
          throw new Error("Failed to load courses");
        }
        return response.json();
      })
      .then((data: Course[]) => setCourses(data))
      .catch(() => setCourseError("Could not load courses"));
  }, []);

  return (
    <div className="app">
      <h1>🤖 LearnOBots AI Learning Assistant</h1>

      <p>Welcome to your AI-powered learning platform.</p>

      <div className="status-box">
        <h2>Backend Connection Status</h2>
        <p>{message}</p>
      </div>

      <div className="courses-section">
        <h2>📚 Available Courses</h2>

        {courseError && <p>{courseError}</p>}

        {courses.length === 0 && !courseError && (
          <p>No courses available yet.</p>
        )}

        {courses.map((course) => (
          <div className="course-card" key={course.id}>
            <h3>{course.title}</h3>
            <p>{course.description}</p>
          </div>
        ))}
      </div>
    </div>
  );
}

export default App;
