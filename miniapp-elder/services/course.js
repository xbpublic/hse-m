const { request, buildRequestId } = require('../utils/request')
const { toQuery } = require('./activity')

function listCoursePlans(params) {
  return request({ url: `/api/user/course-plans${toQuery(params)}` })
}

function getCoursePlanDetail(planId) {
  return request({ url: `/api/user/course-plans/${planId}` })
}

function createCourseEnrollment(planId) {
  return request({
    url: '/api/user/course-enrollments',
    method: 'POST',
    data: {
      planId,
      clientRequestId: buildRequestId('course')
    }
  })
}

function listCourseEnrollments(params) {
  return request({ url: `/api/user/course-enrollments${toQuery(params)}` })
}

module.exports = {
  listCoursePlans,
  getCoursePlanDetail,
  createCourseEnrollment,
  listCourseEnrollments
}
