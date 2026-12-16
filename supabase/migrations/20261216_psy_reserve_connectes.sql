-- Classe privée : tests psychotechniques lisibles par les seuls comptes connectés.
alter policy psy_categories_read on public.psy_categories to authenticated;
alter policy psy_tests_read on public.psy_tests to authenticated;
alter policy psy_questions_read on public.psy_questions to authenticated;
alter policy psy_figures_read on public.psy_figures to authenticated;
revoke select on public.psy_categories, public.psy_figures, public.psy_tests, public.psy_questions, public.psy_test_overview_v from anon;
