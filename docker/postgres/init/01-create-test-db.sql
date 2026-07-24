-- Runs once on first container init (fresh volume). Creates the database used
-- by integration tests when they fall back to the compose PostgreSQL instance.
CREATE DATABASE sakai_test;
