module.exports = {
  extends: ['@commitlint/config-conventional'],
  rules: {
    'scope-enum': [
      2, 
      'always', 
      ['frontend', 'mobile', 'backend', 'ml', 'core', 'deps', 'deps-dev']
    ],
    'scope-empty': [2, 'never'] 
  }
};