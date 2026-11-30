
import axios from "axios";
import { safeErrorData } from "../utils/messages.js";

const defaultApiBaseUrl =
    "https://hypertest-sudheer-1.onrender.com/api/v1";

const configuredApiBaseUrl =
    import.meta.env.VITE_API_BASE_URL?.trim();

const apiBaseUrl = (
    configuredApiBaseUrl || defaultApiBaseUrl
).replace(/\/+$/, "");

const API = axios.create({
    baseURL: apiBaseUrl,
    headers: {
        "Content-Type": "application/json",
        "X-Zaylope-Request": "1",
    },
    withCredentials: true,
    timeout: 15000,
});

API.interceptors.response.use(
    (response) => response,
    (error) => {
        if (error.response) {
            error.response.data = safeErrorData(
                error.response.data,
                error.response.status
            );
        }

        error.message =
            error.response?.data?.detail ||
            "Unable to connect to the server. Please try again.";

        return Promise.reject(error);
    }
);

export default API;
