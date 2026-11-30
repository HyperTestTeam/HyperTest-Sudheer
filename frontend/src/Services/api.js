import { safeErrorData } from '../utils/messages.js';

import axios from "axios";

const defaultApiBaseUrl = import.meta.env.PROD
    ? "https://hypertest-sudheer-1.onrender.com/api/v1"
    : "http://localhost:8080/api/v1";
const configuredApiBaseUrl = import.meta.env.VITE_API_BASE_URL?.trim();
const apiBaseUrl = (configuredApiBaseUrl || defaultApiBaseUrl).replace(/\/+$/, "");

if (!apiBaseUrl) {
    throw new Error("VITE_API_BASE_URL must contain an API base URL.");
}

const API = axios.create({
    baseURL: apiBaseUrl,
    headers: {
        "Content-Type": "application/json",
        "X-Zaylope-Request": "1",
    },
    withCredentials: true,
    timeout: 15000,
});

API.interceptors.response.use(response => {
    return response;
}, error => {
    if (error.response) error.response.data = safeErrorData(error.response.data, error.response.status);
    error.message = error.response ? error.response.data.detail : 'Please check your internet connection and try again.';
    return Promise.reject(error);
});
export default API;


