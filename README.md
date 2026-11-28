# 🏡 PrimeHaven – Real Estate Management Platform

PrimeHaven is a microservices-based real estate management application built using **Spring Boot, React, and PostgreSQL**. It allows agents to manage property listings while clients can browse properties, schedule inspections, and submit inquiries.

## 🏗️ Architecture

```text
             ┌─────────────────┐
             │  Eureka Server  │
             │     :9000       │
             └────────┬────────┘
                      │
       ┌──────────────┼──────────────┐
       │              │              │
   Auth Service  Property Service  Visit Service
     :8011          :8013            :8014
       │              ▲                ▲
       │              └──────┬─────────┘
       │                     │
       │               Inquiry Service
       │                    :8012
       │                     │
       └──────────┐          │
                  ▼          ▼
              ┌─────────────────┐
              │   API Gateway   │
              │      :8000      │
              └────────┬────────┘
                       │
                ┌──────▼──────┐
                │ React UI    │
                └─────────────┘
```

## 🛠️ Tech Stack

- **Backend:** Java, Spring Boot, Spring Cloud
- **Frontend:** React.js
- **Database:** PostgreSQL
- **Security:** Spring Security, JWT
- **Service Discovery:** Netflix Eureka
- **Gateway:** Spring Cloud Gateway
- **Communication:** REST API, RestTemplate
- **Load Balancing:** Spring Cloud LoadBalancer

## ✨ Key Features

- JWT-based authentication and authorization.
- Role-based access for CLIENT and AGENT.
- Property listing management.
- Property inspection scheduling.
- Customer inquiry management.
- Eureka-based service discovery.
- API Gateway routing.
- Inter-service communication using REST APIs.
- Independent PostgreSQL databases for each service.

## 🔗 Inter-Service Communication

- Visit Service communicates with Property Service to validate property availability.
- Inquiry Service communicates with Property Service and Visit Service to retrieve property and inspection information.

## 🚀 Getting Started

1. Clone the repository.
2. Create four PostgreSQL databases using `database/create_databases.sql`.
3. Configure database credentials in each service's `application.properties`.
4. Start Eureka Server, followed by all microservices and API Gateway.
5. Open `http://localhost:9000` to verify service registration.
6. Launch `frontend/index.html` in your browser.

**API Gateway:** `http://localhost:8000`

## 📂 Project Structure

```text
real-estate-platform/
├── database/
├── eureka-server/
├── api-gateway/
├── auth-service/
├── property-service/
├── visit-service/
├── inquiry-service/
└── frontend/
    └── index.html
```

## 🎯 Objective

To demonstrate microservices architecture, secure REST API development, service discovery, database isolation, load balancing, and inter-service communication through a real-world real estate management application.

**PrimeHaven – Simplifying Property Discovery, Scheduling, and Management.**
