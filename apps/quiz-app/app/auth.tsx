import { Redirect } from 'expo-router';

/** OAuth redirect target (quizverse://auth, exp://…/--/auth, http://localhost:8081/auth). */
export default function AuthRedirect() {
  return <Redirect href="/" />;
}
